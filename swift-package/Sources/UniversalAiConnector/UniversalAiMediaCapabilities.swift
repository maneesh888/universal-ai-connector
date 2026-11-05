import UniversalAiConnectorBridge

/// Readiness of host-owned prepared bytes; the connector never requests capture permissions.
public enum UniversalAiMediaHostReadiness: String, Sendable {
    case ready = "READY", notReady = "NOT_READY", unknown = "UNKNOWN"
}

/// Transcription and native audio understanding are independent tasks.
public enum UniversalAiMediaOperation: String, Sendable {
    case imageInput = "IMAGE_INPUT", audioInput = "AUDIO_INPUT"
    case audioTranscription = "AUDIO_TRANSCRIPTION", audioUnderstanding = "AUDIO_UNDERSTANDING"
}

public enum UniversalAiMediaCapabilityState: String, Sendable {
    case supported = "SUPPORTED", unsupported = "UNSUPPORTED", unknown = "UNKNOWN", notReady = "NOT_READY"
}

/// The independent evidence layers for one task using caller-prepared bytes.
public struct UniversalAiMediaCapabilityEvidence: Sendable, Equatable {
    public let modelEndpoint: UniversalAiCapabilitySupportState
    public let connector: UniversalAiCapabilitySupportState
    public let hostReadiness: UniversalAiMediaHostReadiness
    public let state: UniversalAiMediaCapabilityState

    internal init(target: UniversalAiTarget, operation: UniversalAiMediaOperation,
                  readiness: UniversalAiMediaHostReadiness) throws {
        let result: AppleBridgeMediaCapabilityEvidence
        do {
            result = try AppleMediaCapabilityResolver().evidence(
                target: target.toBridge(), operation: operation.rawValue, hostReadiness: readiness.rawValue
            )
        } catch {
            throw UniversalAiConnectorError(trustedCategory: .internal, code: .connectorFailure,
                message: "Media capability lookup failed.")
        }
        self.modelEndpoint = Self.support(result.modelEndpoint)
        self.connector = Self.support(result.connector)
        self.hostReadiness = readiness
        self.state = UniversalAiMediaCapabilityState(rawValue: result.state) ?? .unknown
    }

    internal init(modelEndpoint: UniversalAiCapabilitySupportState,
                  connector: UniversalAiCapabilitySupportState,
                  hostReadiness: UniversalAiMediaHostReadiness,
                  state: UniversalAiMediaCapabilityState) {
        self.modelEndpoint = modelEndpoint
        self.connector = connector
        self.hostReadiness = hostReadiness
        self.state = state
    }

    private static func support(_ raw: String) -> UniversalAiCapabilitySupportState {
        switch raw { case "SUPPORTED": return .supported; case "UNSUPPORTED": return .unsupported; default: return .unknown }
    }

    internal func requireDispatchable() throws {
        let code: String
        switch state {
        case .supported: return
        case .unsupported: code = "unsupported_media"
        case .unknown: code = "media_capability_unknown"
        case .notReady: code = "media_not_ready"
        }
        throw UniversalAiConnectorError(
            trustedCategory: .validation, code: UniversalAiErrorCode(trustedRawValue: code),
            message: state == .unsupported ? "Prepared media is not supported by the current connector paths." :
                "Prepared media capability requirements are not satisfied."
        )
    }
}

/// Immutable selected-model state. Endpoint/API/adapter configuration is scoped to its client.
/// Refresh after model selection or host readiness changes; this value never authorizes dispatch.
public struct UniversalAiMediaCapabilitySnapshot: Sendable, CustomStringConvertible, CustomDebugStringConvertible, CustomReflectable {
    public let target: UniversalAiTarget
    public let hostReadiness: UniversalAiMediaHostReadiness
    public let imageInput: UniversalAiMediaCapabilityEvidence
    public let audioInput: UniversalAiMediaCapabilityEvidence
    public let audioTranscription: UniversalAiMediaCapabilityEvidence
    public let audioUnderstanding: UniversalAiMediaCapabilityEvidence
    public var description: String { "UniversalAiMediaCapabilitySnapshot(redacted)" }
    public var debugDescription: String { description }
    public var customMirror: Mirror { Mirror(self, children: [:]) }
    internal let owner: UniversalAiMediaCapabilityScope

    internal init(target: UniversalAiTarget, readiness: UniversalAiMediaHostReadiness,
                  owner: UniversalAiMediaCapabilityScope,
                  evidence: (UniversalAiTarget, UniversalAiMediaOperation, UniversalAiMediaHostReadiness) throws -> UniversalAiMediaCapabilityEvidence) throws {
        self.target = target
        self.hostReadiness = readiness
        self.owner = owner
        self.imageInput = try evidence(target, .imageInput, readiness)
        self.audioInput = try evidence(target, .audioInput, readiness)
        self.audioTranscription = try evidence(target, .audioTranscription, readiness)
        self.audioUnderstanding = try evidence(target, .audioUnderstanding, readiness)
    }
}

internal final class UniversalAiMediaCapabilityScope: Sendable {}
