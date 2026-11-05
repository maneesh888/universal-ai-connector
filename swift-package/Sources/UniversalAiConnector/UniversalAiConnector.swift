import UniversalAiConnectorBridge

/// The supported Apple client for Adidi Universal AI Connector.
///
/// A connector is reusable and supports concurrent responses and independently
/// created streams. Each returned stream supports one consuming task. Cancelling
/// an operation's consuming task is propagated to Kotlin. Call ``close()`` when
/// the connector is no longer needed; close is safe to repeat, cancels active
/// operations, and is also performed automatically during deinitialization.
public final class UniversalAiConnector: @unchecked Sendable {
    private let bridge: AppleConnectorBridge
    private let modelListOperation: any UniversalAiModelListOperation
    private let lifecycle = LockedConnectorLifecycle()
    private let mediaCapabilityScope = UniversalAiMediaCapabilityScope()
    private let mediaEvidence: @Sendable (UniversalAiTarget, UniversalAiMediaOperation, UniversalAiMediaHostReadiness) throws -> UniversalAiMediaCapabilityEvidence
    private let testingHooks: UniversalAiConnectorTestingHooks

    /// Creates a deterministic, secretless connector.
    public convenience init() {
        self.init(
            bridge: AppleConnectorBridge(),
            testingHooks: UniversalAiConnectorTestingHooks()
        )
    }

    /// Creates a connector with immutable host-owned provider configuration.
    ///
    /// Credential suppliers remain synchronous and are invoked only when a
    /// provider request is built. A supplier failure becomes the same fixed
    /// authentication failure as a missing credential.
    public convenience init(
        configuration: UniversalAiConnectorConfiguration
    ) throws {
        let providers = configuration.providers
        let configuredBridge: AppleConnectorBridge
        do {
            configuredBridge = try AppleConnectorBridge(
                adapterNames: providers.map(\.providerId.rawValue),
                adapterBaseUrls: providers.map(\.baseURL),
                connectTimeoutMillis: configuration.connectTimeoutMillis,
                requestTimeoutMillis: configuration.requestTimeoutMillis,
                hostValueResolver: { adapterName, onValue, onCancelled in
                    guard let provider = providers.first(
                        where: { $0.providerId.rawValue == adapterName }
                    ) else {
                        onValue("")
                        return
                    }
                    do {
                        onValue(try provider.credentialSupplier())
                    } catch is CancellationError {
                        onCancelled()
                    } catch {
                        onValue("")
                    }
                }
            )
        } catch {
            throw UniversalAiContractValidationError(
                code: "invalid_connector_configuration",
                path: "/providers",
                message: "Connector configuration is invalid."
            )
        }
        self.init(
            bridge: configuredBridge,
            testingHooks: UniversalAiConnectorTestingHooks()
        )
    }

    init(
        bridge: AppleConnectorBridge = AppleConnectorBridge(),
        testingHooks: UniversalAiConnectorTestingHooks,
        modelListOperation: (any UniversalAiModelListOperation)? = nil,
        mediaEvidence: @escaping @Sendable (UniversalAiTarget, UniversalAiMediaOperation, UniversalAiMediaHostReadiness) throws -> UniversalAiMediaCapabilityEvidence = {
            try UniversalAiMediaCapabilityEvidence(target: $0, operation: $1, readiness: $2)
        }
    ) {
        self.bridge = bridge
        self.modelListOperation =
            modelListOperation ?? AppleBridgeModelListOperation(bridge: bridge)
        self.testingHooks = testingHooks
        self.mediaEvidence = mediaEvidence
    }

    deinit {
        close()
    }

    /// The package version.
    public var version: String {
        bridge.version()
    }

    /// Cancels active work and releases connector-owned resources.
    ///
    /// Active operations throw `CancellationError`. New response and stream
    /// operations fail with ``UniversalAiConnectorError`` after close begins.
    /// Calling close repeatedly is safe.
    public func close() {
        guard lifecycle.close() else {
            return
        }
        bridge.close()
    }

    /// Returns one deterministic canonical response.
    ///
    /// Cancelling the calling task cancels the Kotlin coroutine and throws
    /// `CancellationError`. Bridge failures are mapped to
    /// ``UniversalAiConnectorError``.
    public func respond(
        to request: UniversalAiRequest
    ) async throws -> UniversalAiResponse {
        guard lifecycle.isOpen else {
            throw Self.closedError
        }
        try Task.checkCancellation()
        do {
            try UniversalAiContractValidation.validateRequest(request)
        } catch let failure as UniversalAiContractValidationError {
            throw failure.requestConnectorError
        }
        try Task.checkCancellation()

        let operationIdentifier = UUID()
        let lifecycle = self.lifecycle
        let state = LockedOperationState<UniversalAiResponse> {
            lifecycle.unregister(operationIdentifier)
        }
        guard lifecycle.register(
            operationIdentifier,
            onClose: {
                state.cancel()
            }
        ) else {
            throw Self.closedError
        }

        return try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { continuation in
                guard state.installContinuation(continuation) else {
                    return
                }
                guard state.isActive else {
                    return
                }

                let handle = bridge.respond(
                    request: request.toBridge(),
                    onSuccess: { response in
                        state.succeed(Self.map(response))
                    },
                    onError: { error in
                        state.fail(Self.map(error))
                    },
                    onCancelled: {
                        state.cancel()
                    }
                )
                let handleBox = AppleCancellationHandleBox(handle)
                testingHooks.beforeResponseCancellationInstallation()
                state.installCancellation {
                    handleBox.cancel()
                }
            }
        } onCancel: {
            state.cancel()
        }
    }

    /// Executes a typed request, lowering only pure text to the existing V1 pipeline.
    public func respond(
        to request: UniversalAiContentRequest
    ) async throws -> UniversalAiResponse {
        guard lifecycle.isOpen else { throw Self.closedError }
        try Task.checkCancellation()
        try preflightMedia(request)
        let text = try request.textRequest()
        try Task.checkCancellation()
        return try await respond(to: text)
    }

    /// Preflights eagerly. A rejected stream retains only its sanitized failure.
    public func stream(
        request: UniversalAiContentRequest
    ) -> AsyncThrowingStream<UniversalAiStreamEvent, Error> {
        let failure: Error
        do {
            guard lifecycle.isOpen else { throw Self.closedError }
            try Task.checkCancellation()
            try preflightMedia(request)
            let text = try request.textRequest()
            try Task.checkCancellation()
            return stream(request: text)
        } catch {
            failure = error
        }
        return AsyncThrowingStream { continuation in
            continuation.finish(throwing: failure)
        }
    }

    /// Data-only selected-model capabilities. No request, credential lookup or model self-probe.
    public func mediaCapabilities(
        for target: UniversalAiTarget,
        hostReadiness: UniversalAiMediaHostReadiness = .unknown
    ) async throws -> UniversalAiMediaCapabilitySnapshot {
        guard lifecycle.isOpen else { throw Self.closedError }
        try Task.checkCancellation()
        do {
            try UniversalAiContractValidation.validateProviderId(target.providerId.rawValue, path: "/target/providerId")
            try UniversalAiContractValidation.validateModelId(target.modelId.rawValue, path: "/target/modelId")
            let snapshot = try UniversalAiMediaCapabilitySnapshot(target: target, readiness: hostReadiness,
                owner: mediaCapabilityScope, evidence: mediaEvidence)
            try Task.checkCancellation()
            return snapshot
        } catch let failure as UniversalAiContractValidationError {
            throw failure.requestConnectorError
        } catch is CancellationError {
            throw CancellationError()
        } catch let failure as UniversalAiConnectorError {
            throw failure
        } catch {
            throw UniversalAiConnectorError(trustedCategory: .internal, code: .connectorFailure,
                message: "Media capability lookup failed.")
        }
    }

    /// Supply the latest host readiness and selection; snapshots from another client are invalid.
    public func isCurrent(_ snapshot: UniversalAiMediaCapabilitySnapshot,
                          for target: UniversalAiTarget,
                          hostReadiness: UniversalAiMediaHostReadiness) -> Bool {
        guard lifecycle.isOpen, snapshot.owner === mediaCapabilityScope,
              snapshot.target == target, snapshot.hostReadiness == hostReadiness,
              let current = try? UniversalAiMediaCapabilitySnapshot(target: target, readiness: hostReadiness,
                  owner: mediaCapabilityScope, evidence: mediaEvidence) else { return false }
        return current.imageInput == snapshot.imageInput && current.audioInput == snapshot.audioInput &&
            current.audioTranscription == snapshot.audioTranscription && current.audioUnderstanding == snapshot.audioUnderstanding
    }

    private func preflightMedia(_ request: UniversalAiContentRequest) throws {
        for item in request.input {
            for part in item.content {
                let operation: UniversalAiMediaOperation
                switch part {
                case .text: continue
                case .image: operation = .imageInput
                case .audio: operation = .audioInput
                }
                try mediaEvidence(request.target, operation, .ready).requireDispatchable()
            }
        }
    }

    /// Lists a bounded, deterministically ordered model snapshot for one provider.
    ///
    /// Providers without a compatible model-list endpoint return `.unsupported`.
    /// Authentication, authorization, rate limiting, transport, and malformed
    /// responses throw ``UniversalAiConnectorError``. Cancelling the calling task
    /// throws `CancellationError` and cancels the underlying request.
    public func listModels(
        providerId: UniversalAiProviderId
    ) async throws -> UniversalAiModelListResult {
        guard lifecycle.isOpen else {
            throw Self.closedError
        }
        try Task.checkCancellation()

        let operationIdentifier = UUID()
        let lifecycle = self.lifecycle
        let state = LockedOperationState<UniversalAiModelListResult> {
            lifecycle.unregister(operationIdentifier)
        }
        guard lifecycle.register(
            operationIdentifier,
            onClose: {
                state.cancel()
            }
        ) else {
            throw Self.closedError
        }

        return try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { continuation in
                guard state.installContinuation(continuation) else {
                    return
                }
                guard state.isActive else {
                    return
                }

                let cancellation = modelListOperation.start(
                    adapterName: providerId.rawValue,
                    onSuccess: { result in
                        state.succeed(Self.map(result))
                    },
                    onError: { error in
                        state.fail(Self.map(error))
                    },
                    onCancelled: {
                        state.cancel()
                    }
                )
                state.installCancellation {
                    cancellation.cancel()
                }
            }
        } onCancel: {
            state.cancel()
        }
    }

    /// Returns an ordered canonical event stream.
    ///
    /// Each returned stream supports one consumer. Concurrent iteration of the
    /// same stream is outside the supported contract; create a separate stream
    /// for each concurrent operation.
    ///
    /// The explicit `response.completed` terminal event is yielded before the
    /// stream finishes normally. Operation failures are thrown out of band and
    /// caller cancellation remains `CancellationError`.
    ///
    /// Cancelling the consuming Swift task while it awaits the next event cancels
    /// the Kotlin coroutine exactly once and makes that read throw
    /// `CancellationError`, even when the returned stream remains strongly
    /// retained. A normal `for try await` break does not request prompt
    /// cancellation while the stream remains retained; the underlying work ends
    /// when its iterator and sequence are released.
    public func stream(
        request: UniversalAiRequest
    ) -> AsyncThrowingStream<UniversalAiStreamEvent, Error> {
        let operationIdentifier = UUID()
        let lifecycle = self.lifecycle
        let state = LockedStreamState<UniversalAiStreamEvent> {
            lifecycle.unregister(operationIdentifier)
        }
        let testingHooks = self.testingHooks
        let registered = lifecycle.register(
            operationIdentifier,
            onClose: {
                state.cancel()
            }
        )
        if !registered {
            state.fail(Self.closedError)
        }

        let callbackStream = AsyncThrowingStream<UniversalAiStreamEvent, Error> {
            continuation in
            continuation.onTermination = { @Sendable _ in
                state.cancel()
            }
            guard state.installContinuation(continuation) else {
                return
            }

            if Task.isCancelled {
                state.cancel()
                return
            }
            do {
                try UniversalAiContractValidation.validateRequest(request)
            } catch let failure as UniversalAiContractValidationError {
                state.fail(failure.requestConnectorError)
                return
            } catch {
                state.fail(error)
                return
            }
            if Task.isCancelled {
                state.cancel()
                return
            }
            guard state.isActive else {
                return
            }

            let handle = bridge.stream(
                request: request.toBridge(),
                onEvent: { event in
                    let mappedEvent = Self.map(event)
                    if mappedEvent.terminal {
                        state.yieldTerminal(mappedEvent)
                    } else {
                        state.yield(mappedEvent)
                    }
                },
                onComplete: {
                    state.finish()
                },
                onError: { error in
                    state.fail(Self.map(error))
                }
            )
            let handleBox = AppleCancellationHandleBox(handle)
            testingHooks.beforeStreamCancellationInstallation()
            if Task.isCancelled {
                state.cancel()
            }
            state.installCancellation {
                handleBox.cancel()
                testingHooks.onStreamCancellationRequested()
            }
            if Task.isCancelled {
                state.cancel()
            }
        }

        return callbackStream
    }

    func resetDiagnosticsForTesting() {
        bridge.resetInstrumentation()
    }

    func diagnosticsForTesting() -> UniversalAiConnectorDiagnostics {
        let snapshot = bridge.instrumentationSnapshot()
        return UniversalAiConnectorDiagnostics(
            responseCancellations: Int(snapshot.responseCancellations),
            streamCancellations: Int(snapshot.streamCancellations)
        )
    }

    private static let closedError = UniversalAiConnectorError(
        trustedCategory: .validation,
        code: .invalidRequest,
        message: "The Adidi Universal AI Connector is closed."
    )

    private static func map(
        _ error: AppleBridgeError
    ) -> UniversalAiConnectorError {
        UniversalAiConnectorError(
            trustedCategory: UniversalAiErrorCategory(
                trustedRawValue: error.category
            ),
            code: UniversalAiErrorCode(trustedRawValue: error.code),
            message: error.message,
            metadata: error.metadata.map(map),
            extensions: map(error.extensions)
        )
    }

    private static func map(
        _ response: AppleBridgeResponse
    ) -> UniversalAiResponse {
        UniversalAiResponse(
            contractVersion: response.contractVersion,
            id: UniversalAiResponseId(rawValue: response.id),
            requestId: response.requestId.map(UniversalAiRequestId.init),
            target: map(response.target),
            outputs: response.outputs.map(map),
            usage: response.usage.map(map),
            completionReason: UniversalAiCompletionReason(
                rawValue: response.completionReason
            ),
            extensions: map(response.extensions)
        )
    }

    private static func map(
        _ result: AppleBridgeModelListResult
    ) -> UniversalAiModelListResult {
        let providerId = UniversalAiProviderId(rawValue: result.adapterName)
        guard result.supported else {
            return .unsupported(providerId: providerId)
        }
        return .supported(
            providerId: providerId,
            models: result.models.map(map)
        )
    }

    private static func map(
        _ model: AppleBridgeModelDescriptor
    ) -> UniversalAiModelDescriptor {
        let declarations = Dictionary(
            uniqueKeysWithValues: model.capabilities.map { declaration in
                (
                    UniversalAiCapabilityName(
                        trustedRawValue: declaration.name
                    ),
                    UniversalAiCapabilityDeclaration(
                        trustedSupport: UniversalAiCapabilitySupport(
                            trustedRawValue: declaration.support
                        ),
                        limits: Dictionary(
                            uniqueKeysWithValues: declaration.limits.map {
                                entry in
                                (
                                    UniversalAiCapabilityLimitName(
                                        trustedRawValue: entry.name
                                    ),
                                    entry.value
                                )
                            }
                        ),
                        extensions: map(declaration.extensions)
                    )
                )
            }
        )
        return UniversalAiModelDescriptor(
            trustedContractVersion: model.contractVersion,
            target: map(model.target),
            displayName: model.displayName,
            limits: model.limits.map { limits in
                UniversalAiModelTokenLimits(
                    trustedContextWindowTokens:
                        limits.hasContextWindowTokens
                        ? limits.contextWindowTokens : nil,
                    maxInputTokens:
                        limits.hasMaxInputTokens ? limits.maxInputTokens : nil,
                    maxOutputTokens:
                        limits.hasMaxOutputTokens ? limits.maxOutputTokens : nil
                )
            },
            capabilities: UniversalAiCapabilitySet(
                trustedDeclarations: declarations
            ),
            extensions: map(model.extensions)
        )
    }

    private static func map(
        _ event: AppleBridgeStreamEvent
    ) -> UniversalAiStreamEvent {
        UniversalAiStreamEvent(
            contractVersion: event.contractVersion,
            type: UniversalAiStreamEventType(rawValue: event.type),
            terminal: event.terminal,
            sequence: event.sequence,
            responseId: UniversalAiResponseId(rawValue: event.responseId),
            requestId: event.requestId.map(UniversalAiRequestId.init),
            outputId: event.outputId.map(UniversalAiOutputId.init),
            outputIndex: event.hasOutputIndex ? Int(event.outputIndex) : nil,
            delta: event.delta,
            output: event.output.map(map),
            usage: event.usage.map(map),
            response: event.response.map(map),
            extensions: map(event.extensions)
        )
    }

    internal static func map(_ target: AppleBridgeTarget) -> UniversalAiTarget {
        UniversalAiTarget(
            providerId: UniversalAiProviderId(
                rawValue: target.providerRawValue
            ),
            modelId: UniversalAiModelId(rawValue: target.modelRawValue)
        )
    }

    private static func map(_ output: AppleBridgeOutput) -> UniversalAiOutput {
        UniversalAiOutput(
            id: UniversalAiOutputId(rawValue: output.id),
            index: Int(output.index),
            kind: UniversalAiOutputKind(rawValue: output.kind),
            text: output.text,
            structuredJson: output.structuredJson.map {
                UniversalAiStructuredOutputValue(value: map($0))
            },
            extensions: map(output.extensions)
        )
    }

    private static func map(_ usage: AppleBridgeUsage) -> UniversalAiUsage {
        UniversalAiUsage(
            inputTokens: usage.inputTokens,
            outputTokens: usage.outputTokens,
            totalTokens: usage.totalTokens,
            inputDetails: Dictionary(
                uniqueKeysWithValues: usage.inputDetails.map {
                    ($0.name, $0.value)
                }
            ),
            outputDetails: Dictionary(
                uniqueKeysWithValues: usage.outputDetails.map {
                    ($0.name, $0.value)
                }
            ),
            extensions: map(usage.extensions)
        )
    }

    internal static func map(
        _ extensions: AppleBridgeExtensions
    ) -> UniversalAiExtensions {
        UniversalAiExtensions(
            trustedEntries: Dictionary(
                uniqueKeysWithValues: extensions.entries.map {
                    (
                        UniversalAiExtensionNamespace(
                            trustedRawValue: $0.namespace_
                        ),
                        map($0.payload)
                    )
                }
            )
        )
    }

    private static func map(
        _ object: AppleBridgeJsonObject
    ) -> UniversalAiJsonObject {
        UniversalAiJsonObject(
            Dictionary(
                uniqueKeysWithValues: object.entries.map {
                    ($0.name, map($0.value))
                }
            )
        )
    }

    internal static func map(
        _ value: AppleBridgeJsonValue
    ) -> UniversalAiJsonValue {
        switch value {
        case is AppleBridgeJsonNull:
            return .null
        case let value as AppleBridgeJsonBoolean:
            return .boolean(value.value)
        case let value as AppleBridgeJsonString:
            return .string(value.value)
        case let value as AppleBridgeJsonNumber:
            return .number(
                UniversalAiJsonNumber(trustedRawValue: value.rawValue)
            )
        case let value as AppleBridgeJsonArray:
            return .array(value.values.map(map))
        case let value as AppleBridgeJsonObject:
            return .object(map(value))
        default:
            preconditionFailure("Unsupported private Apple bridge JSON value.")
        }
    }
}

internal extension UniversalAiRequest {
    func toBridge() -> AppleBridgeRequest {
        AppleBridgeRequest(
            contractVersion: contractVersion,
            target: target.toBridge(),
            input: input.map { $0.toBridge() },
            responseFormat: responseFormat.toBridge(),
            generation: generation.toBridge(),
            extensions: extensions.toBridge()
        )
    }
}

internal extension UniversalAiTarget {
    func toBridge() -> AppleBridgeTarget {
        AppleBridgeTarget(
            providerRawValue: providerId.rawValue,
            modelRawValue: modelId.rawValue
        )
    }
}

private extension UniversalAiTextInput {
    func toBridge() -> AppleBridgeTextInput {
        AppleBridgeTextInput(role: role.rawValue, content: content)
    }
}

private extension UniversalAiResponseFormat {
    func toBridge() -> AppleBridgeResponseFormat {
        AppleBridgeResponseFormat(
            kind: kind.rawValue,
            schema: schema?.value.toBridge()
        )
    }
}

private extension UniversalAiGenerationParameters {
    func toBridge() -> AppleBridgeGenerationParameters {
        AppleBridgeGenerationParameters(
            hasMaxOutputTokens: maxOutputTokens != nil,
            maxOutputTokens: Int64(maxOutputTokens ?? 0),
            hasTemperature: temperature != nil,
            temperature: temperature ?? 0,
            hasTopP: topP != nil,
            topP: topP ?? 0,
            stopSequences: stopSequences
        )
    }
}

private extension UniversalAiExtensions {
    func toBridge() -> AppleBridgeExtensions {
        AppleBridgeExtensions(
            entries: entries.map {
                AppleBridgeExtensionEntry(
                    namespace: $0.key.rawValue,
                    payload: $0.value.toBridge()
                )
            }
        )
    }
}

private extension UniversalAiJsonObject {
    func toBridge() -> AppleBridgeJsonObject {
        AppleBridgeJsonObject(
            entries: members.map {
                AppleBridgeJsonObjectEntry(
                    name: $0.key,
                    value: $0.value.toBridge()
                )
            }
        )
    }
}

internal extension UniversalAiJsonValue {
    func toBridge() -> AppleBridgeJsonValue {
        switch self {
        case .null:
            return AppleBridgeJsonNull()
        case let .boolean(value):
            return AppleBridgeJsonBoolean(value: value)
        case let .string(value):
            return AppleBridgeJsonString(value: value)
        case let .number(value):
            return AppleBridgeJsonNumber(rawValue: value.rawValue)
        case let .array(values):
            return AppleBridgeJsonArray(values: values.map { $0.toBridge() })
        case let .object(value):
            return value.toBridge()
        }
    }
}
