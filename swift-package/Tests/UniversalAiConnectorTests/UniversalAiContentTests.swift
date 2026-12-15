import Foundation
import XCTest
@testable import UniversalAiConnector

final class UniversalAiContentTests: XCTestCase {
    func testCapabilityQueryRejectsInvalidTargetsBeforeBridgeWithNativeErrors() async throws {
        let lookups = ContentLookupCounter()
        let connector = UniversalAiConnector(testingHooks: UniversalAiConnectorTestingHooks(),
            mediaEvidence: { _, _, _ in
                lookups.increment()
                throw NSError(domain: "private-bridge-marker", code: 1)
            })
        defer { connector.close() }
        let cases = [("", "model", "/target/providerId", "invalid_provider_id"),
                     ("INVALID", "model", "/target/providerId", "invalid_provider_id"),
                     ("fixture", "", "/target/modelId", "invalid_model_id"),
                     ("fixture", "private model", "/target/modelId", "invalid_model_id")]
        for (provider, model, path, code) in cases {
            let target = UniversalAiTarget(providerId: .init(rawValue: provider), modelId: .init(rawValue: model))
            do { _ = try await connector.mediaCapabilities(for: target); XCTFail("Expected invalid target") }
            catch let error as UniversalAiConnectorError {
                XCTAssertEqual(error.category, .validation)
                XCTAssertEqual(error.code, .invalidRequest)
                XCTAssertEqual(error.metadata?.members["path"], .string(path))
                XCTAssertEqual(error.metadata?.members["validationCode"], .string(code))
                XCTAssertFalse(String(reflecting: error).contains("private model"))
            } catch { XCTFail("Expected Swift-native connector error") }
        }
        XCTAssertEqual(lookups.value, 0)
        let task = Task {
            withUnsafeCurrentTask { $0?.cancel() }
            do { _ = try await connector.mediaCapabilities(for: contentTarget()); XCTFail("Expected cancellation") }
            catch is CancellationError {} catch { XCTFail("Expected Swift cancellation") }
        }
        await task.value
        XCTAssertEqual(lookups.value, 0)
    }

    func testCapabilityQueryRedactsUnexpectedForeignErrors() async throws {
        let connector = UniversalAiConnector(testingHooks: UniversalAiConnectorTestingHooks(),
            mediaEvidence: { _, _, _ in throw NSError(domain: "private-bridge-marker", code: 1) })
        defer { connector.close() }
        do { _ = try await connector.mediaCapabilities(for: contentTarget()); XCTFail("Expected query failure") }
        catch let error as UniversalAiConnectorError {
            XCTAssertEqual(error.category, .internal)
            XCTAssertEqual(error.code, .connectorFailure)
            XCTAssertEqual(error.message, "Media capability lookup failed.")
            XCTAssertFalse(String(reflecting: error).contains("private-bridge-marker"))
        } catch { XCTFail("Expected Swift-native connector error") }
    }

    func testSelectedModelCapabilitiesStayConservativeAndBindSelectionReadinessAndClient() async throws {
        let first = UniversalAiConnector()
        let second = UniversalAiConnector()
        defer { first.close(); second.close() }
        let target = contentTarget()
        let snapshot = try await first.mediaCapabilities(for: target, hostReadiness: .ready)
        for evidence in [snapshot.imageInput, snapshot.audioInput, snapshot.audioTranscription, snapshot.audioUnderstanding] {
            XCTAssertEqual(evidence.modelEndpoint, .unknown)
            XCTAssertEqual(evidence.connector, .unsupported)
            XCTAssertEqual(evidence.state, .unsupported)
            XCTAssertEqual(evidence.hostReadiness, .ready)
        }
        XCTAssertTrue(Mirror(reflecting: snapshot).children.isEmpty)
        XCTAssertEqual(String(reflecting: snapshot), "UniversalAiMediaCapabilitySnapshot(redacted)")
        XCTAssertTrue(first.isCurrent(snapshot, for: target, hostReadiness: .ready))
        XCTAssertFalse(second.isCurrent(snapshot, for: target, hostReadiness: .ready))
        XCTAssertFalse(first.isCurrent(snapshot, for: contentTarget("another"), hostReadiness: .ready))
        XCTAssertFalse(first.isCurrent(snapshot, for: target, hostReadiness: .notReady))
        first.close()
        XCTAssertFalse(first.isCurrent(snapshot, for: target, hostReadiness: .ready))
        do { _ = try await first.mediaCapabilities(for: target); XCTFail("Expected closed query") }
        catch let error as UniversalAiConnectorError { XCTAssertEqual(error.code, .invalidRequest) }
    }

    func testUnknownAndNotReadyMediaFailBeforeAnyBridgeOperation() async throws {
        for state in [UniversalAiMediaCapabilityState.unknown, .notReady] {
            let operations = ContentLookupCounter()
            let connector = UniversalAiConnector(testingHooks: UniversalAiConnectorTestingHooks(
                    beforeResponseCancellationInstallation: { operations.increment() },
                    beforeStreamCancellationInstallation: { operations.increment() }),
                mediaEvidence: { _, _, _ in
                    UniversalAiMediaCapabilityEvidence(modelEndpoint: state == .unknown ? .unknown : .supported,
                        connector: .supported, hostReadiness: state == .notReady ? .notReady : .ready, state: state)
                })
            defer { connector.close() }
            let request = try contentRequest([.image(UniversalAiImageContent(mimeType: "image/png", data: Data([1])))])
            let expected = state == .unknown ? "media_capability_unknown" : "media_not_ready"
            do { _ = try await connector.respond(to: request); XCTFail("Expected fail-closed response") }
            catch let error as UniversalAiConnectorError { XCTAssertEqual(error.code.rawValue, expected) }
            do {
                for try await _ in connector.stream(request: request) { XCTFail("Unexpected event") }
                XCTFail("Expected fail-closed stream")
            } catch let error as UniversalAiConnectorError { XCTAssertEqual(error.code.rawValue, expected) }
            XCTAssertEqual(operations.value, 0)
        }
    }

    func testPreparedBytesSnapshotMutableAndNoCopyAliases() throws {
        let source = NSMutableData(data: Data([1, 2, 3, 4]))
        let aliased = Data(bytesNoCopy: source.mutableBytes, count: source.length, deallocator: .none)
        let image = try UniversalAiImageContent(mimeType: "image/png", data: aliased)
        let audio = try UniversalAiAudioContent(mimeType: "audio/wav", data: aliased)
        source.mutableBytes.storeBytes(of: UInt8(9), as: UInt8.self)
        XCTAssertEqual(image.data, Data([1, 2, 3, 4]))
        XCTAssertEqual(audio.data, Data([1, 2, 3, 4]))
        var imageSnapshot = image.data
        var audioSnapshot = audio.data
        imageSnapshot[0] = 7
        audioSnapshot[0] = 8
        XCTAssertEqual(image.data, Data([1, 2, 3, 4]))
        XCTAssertEqual(audio.data, Data([1, 2, 3, 4]))
        withExtendedLifetime(source) {}
    }

    func testTextSnapshotSurvivesMutableNSStringAlias() throws {
        let source = NSMutableString(string: "before")
        let input = try UniversalAiContentInput(role: .user, content: [.text(source as String)])
        let request = try UniversalAiContentRequest(target: contentTarget(), input: [input])
        source.setString("after")
        XCTAssertEqual(input.content, [.text("before")])
        XCTAssertEqual(try UniversalAiContentRequest.fromJson(request.toJson()), request)
    }

    func testMediaBoundsAndHostHints() throws {
        let data = Data([1])
        for mime in ["image/gif", "IMAGE/PNG", "image/png; private=marker"] {
            XCTAssertThrowsError(try UniversalAiImageContent(mimeType: mime, data: data))
        }
        for mime in ["audio/mp3", "audio/ogg", "AUDIO/WAV"] {
            XCTAssertThrowsError(try UniversalAiAudioContent(mimeType: mime, data: data))
        }
        for count in [0, 262_145] {
            XCTAssertThrowsError(try UniversalAiImageContent(mimeType: "image/png", data: Data(repeating: 1, count: count)))
            XCTAssertThrowsError(try UniversalAiAudioContent(mimeType: "audio/wav", data: Data(repeating: 1, count: count)))
        }
        XCTAssertEqual(try UniversalAiImageContent(mimeType: "image/jpeg", data: Data(repeating: 1, count: 262_144)).byteCount, 262_144)
        XCTAssertEqual(try UniversalAiAudioContent(mimeType: "audio/mpeg", data: Data(repeating: 1, count: 262_144)).byteCount, 262_144)
        for (width, height) in [(1, nil), (nil, 1), (0, 1), (1, 4097), (-1, 1)] as [(Int?, Int?)] {
            XCTAssertThrowsError(try UniversalAiImageContent(mimeType: "image/png", data: data, width: width, height: height))
        }
        _ = try UniversalAiImageContent(mimeType: "image/png", data: data, width: 1, height: 4096)
        for duration in [Int64(0), -1, 60_001, Int64.max] {
            XCTAssertThrowsError(try UniversalAiAudioContent(mimeType: "audio/wav", data: data, durationMillis: duration))
        }
        _ = try UniversalAiAudioContent(mimeType: "audio/wav", data: data, durationMillis: 60_000)
    }

    func testTextRoleCountAndAggregateBounds() throws {
        XCTAssertThrowsError(try UniversalAiContentInput(role: .user, content: []))
        XCTAssertThrowsError(try UniversalAiContentInput(role: .user, content: [.text(" \n\t")]))
        XCTAssertThrowsError(try UniversalAiContentInput(role: .user, content: [.text("\u{0085}")])) { error in
            guard let failure = error as? UniversalAiContractValidationError else {
                return XCTFail("Expected native contract validation error")
            }
            XCTAssertEqual(failure.code, "blank_input_content")
            XCTAssertEqual(failure.path, "/content")
        }
        for codePoint in 0x001C...0x001F {
            let control = String(UnicodeScalar(codePoint)!)
            XCTAssertThrowsError(try UniversalAiContentInput(role: .user, content: [.text(control)])) { error in
                guard let failure = error as? UniversalAiContractValidationError else {
                    return XCTFail("Expected native contract validation error")
                }
                XCTAssertEqual(failure.code, "blank_input_content")
                XCTAssertEqual(failure.path, "/content")
            }
        }
        let unicodeBlankWire = try contentRequest([.text("a")]).toJson()
            .replacingOccurrences(of: "\"text\":\"a\"", with: "\"text\":\"\\u0085\"")
        XCTAssertThrowsError(try UniversalAiContentRequest.fromJson(unicodeBlankWire)) { error in
            guard let failure = error as? UniversalAiContractValidationError else {
                return XCTFail("Expected native contract validation error")
            }
            XCTAssertEqual(failure.code, "blank_input_content")
            XCTAssertEqual(failure.path, "/input/0/content/0/text")
        }
        XCTAssertThrowsError(try UniversalAiContentInput(role: .user, content: [.text(String(repeating: "é", count: 131_073))]))
        let maxText = String(repeating: "a", count: 262_144)
        let maxItem = try UniversalAiContentInput(role: .user, content: [.text(maxText)])
        XCTAssertThrowsError(try UniversalAiContentInput(role: .user, content: [.text(maxText), .text("a")]))
        XCTAssertThrowsError(try UniversalAiContentInput(role: .user, content: Array(repeating: .text("a"), count: 65)))
        let one = try UniversalAiContentInput(role: .user, content: [.text("a")])
        XCTAssertThrowsError(try UniversalAiContentRequest(target: contentTarget(), input: []))
        XCTAssertThrowsError(try UniversalAiContentRequest(target: contentTarget(), input: Array(repeating: one, count: 65)))
        let two = try UniversalAiContentInput(role: .user, content: [.text("a"), .text("b")])
        XCTAssertThrowsError(try UniversalAiContentRequest(target: contentTarget(), input: Array(repeating: two, count: 33)))
        _ = try UniversalAiContentRequest(target: contentTarget(), input: [maxItem, maxItem])
        XCTAssertThrowsError(try UniversalAiContentRequest(target: contentTarget(), input: [maxItem, maxItem, one]))
        _ = try UniversalAiContentRequest(target: contentTarget(), input: Array(repeating: one, count: 64))
        _ = try UniversalAiContentInput(role: .user, content: [.text(String(repeating: "é", count: 131_072))])
        let largeImage = UniversalAiContentPart.image(try UniversalAiImageContent(mimeType: "image/png", data: Data(repeating: 1, count: 262_144)))
        let largeAudio = UniversalAiContentPart.audio(try UniversalAiAudioContent(mimeType: "audio/wav", data: Data(repeating: 1, count: 262_144)))
        _ = try contentRequest([largeImage, largeAudio])
        XCTAssertThrowsError(try contentRequest([largeImage, largeAudio, .text("x")]))
        let media = UniversalAiContentPart.image(try UniversalAiImageContent(mimeType: "image/png", data: Data([1])))
        for role in [UniversalAiInputRole.system, .developer, .assistant, UniversalAiInputRole(rawValue: "future_role")] {
            XCTAssertThrowsError(try UniversalAiContentInput(role: role, content: [media]))
        }
        let future = try UniversalAiContentInput(role: UniversalAiInputRole(rawValue: "future_role"), content: [.text("value")])
        XCTAssertEqual(future.role.rawValue, "future_role")
    }

    func testCanonicalRoundTripPreservesPartsHintsRolesAndExactNumbers() throws {
        let namespace = try UniversalAiExtensionNamespace(rawValue: "test.content")
        let number = try UniversalAiJsonNumber(rawValue: "9007199254740993123456789")
        let extensions = try UniversalAiExtensions([namespace: UniversalAiJsonObject(["precise": .number(number)])])
        let request = try UniversalAiContentRequest(
            target: contentTarget(),
            input: [
                UniversalAiContentInput(role: .system, content: [.text("system")]),
                UniversalAiContentInput(role: .user, content: [
                    .text("before"),
                    .image(UniversalAiImageContent(mimeType: "image/png", data: Data([1, 2, 3]), width: 12, height: 20)),
                    .text("between"),
                    .audio(UniversalAiAudioContent(mimeType: "audio/wav", data: Data([4, 5]), durationMillis: 34)),
                    .text("after"),
                ]),
            ],
            generation: UniversalAiGenerationParameters(maxOutputTokens: 12, temperature: 0.25, topP: 0.5, stopSequences: ["stop"]),
            extensions: extensions
        )
        let json = try request.toJson()
        XCTAssertTrue(json.contains("\"contractVersion\":\"2\""))
        XCTAssertTrue(json.contains(number.rawValue))
        XCTAssertEqual(try UniversalAiContentRequest.fromJson(json), request)
        XCTAssertEqual(request.contractVersion, "2")
        XCTAssertEqual(UniversalAiRequest.currentContractVersion, "1")
    }

    func testCanonicalDecoderRejectsUnknownKindsMajorSourcesAndNoncanonicalBase64() throws {
        let request = try contentRequest([.image(UniversalAiImageContent(mimeType: "image/png", data: Data([1])))])
        let json = try request.toJson()
        for invalid in [
            json.replacingOccurrences(of: "\"contractVersion\":\"2\"", with: "\"contractVersion\":\"1\""),
            json.replacingOccurrences(of: "\"type\":\"image\"", with: "\"type\":\"unknown\""),
            json.replacingOccurrences(of: "AQ==", with: "AQ"),
            json.replacingOccurrences(of: "AQ==", with: "AR=="),
            json.replacingOccurrences(of: "\"data\":\"AQ==\"", with: "\"url\":\"https://example.invalid/private\""),
            String(repeating: " ", count: 1_048_577),
        ] {
            XCTAssertThrowsError(try UniversalAiContentRequest.fromJson(invalid)) { error in
                XCTAssertFalse(String(reflecting: error).contains("https://example.invalid/private"))
            }
        }
    }

    func testCanonicalDecoderRetainsSafeValidationCodeAndPath() throws {
        let request = try contentRequest([.image(UniversalAiImageContent(mimeType: "image/png", data: Data([1])))])
        let json = try request.toJson()
        let cases = [
            (json.replacingOccurrences(of: "\"contractVersion\":\"2\"", with: "\"contractVersion\":\"3\""),
             "unsupported_contract_version", "/contractVersion"),
            (json.replacingOccurrences(of: "\"type\":\"image\"", with: "\"type\":\"unknown\""),
             "unsupported_content_kind", "/input/0/content/0/type"),
            (json.replacingOccurrences(of: "AQ==", with: "AR=="),
             "invalid_media_encoding", "/input/0/content/0/data"),
        ]
        for (wire, code, path) in cases {
            XCTAssertThrowsError(try UniversalAiContentRequest.fromJson(wire)) { error in
                guard let failure = error as? UniversalAiContractValidationError else {
                    return XCTFail("Expected native contract validation error")
                }
                XCTAssertEqual(failure.code, code)
                XCTAssertEqual(failure.path, path)
            }
        }
    }

    func testPureTextRespondAndStreamMatchReleasedPipeline() async throws {
        let connector = UniversalAiConnector()
        defer { connector.close() }
        let request = try UniversalAiContentRequest(target: contentTarget(), input: [
            UniversalAiContentInput(role: .system, content: [.text("a"), .text(" b")]),
            UniversalAiContentInput(role: .user, content: [.text("c "), .text("d")]),
        ])
        let lowered = UniversalAiRequest(target: contentTarget(), input: [
            UniversalAiTextInput(role: .system, content: "a b"),
            UniversalAiTextInput(role: .user, content: "c d"),
        ])
        let actual = try await connector.respond(to: request)
        let expected = try await connector.respond(to: lowered)
        XCTAssertEqual(actual, expected)
        var typedEvents: [UniversalAiStreamEvent] = []
        var v1Events: [UniversalAiStreamEvent] = []
        for try await event in connector.stream(request: request) { typedEvents.append(event) }
        for try await event in connector.stream(request: lowered) { v1Events.append(event) }
        XCTAssertEqual(typedEvents, v1Events)
        XCTAssertTrue(typedEvents.last?.terminal == true)
    }

    func testUnsupportedMediaNeverResolvesCredentialsForResponseOrStream() async throws {
        let lookups = ContentLookupCounter()
        let connector = try UniversalAiConnector(configuration: UniversalAiConnectorConfiguration(providers: [
            UniversalAiProviderConfiguration(
                providerId: UniversalAiProviderId(rawValue: "openai"),
                baseURL: "https://api.example.invalid/v1",
                credentialSupplier: { lookups.increment(); return "" }
            ),
        ]))
        defer { connector.close() }
        let capabilities = try await connector.mediaCapabilities(for: contentTarget("openai"), hostReadiness: .ready)
        XCTAssertTrue(connector.isCurrent(capabilities, for: contentTarget("openai"), hostReadiness: .ready))
        for part in [
            UniversalAiContentPart.image(try UniversalAiImageContent(mimeType: "image/png", data: Data([1]))),
            .audio(try UniversalAiAudioContent(mimeType: "audio/mpeg", data: Data([2]))),
        ] {
            let request = try contentRequest([.text("private marker"), part], target: contentTarget("openai"))
            do {
                _ = try await connector.respond(to: request)
                XCTFail("Expected media rejection.")
            } catch { assertUnsupportedMedia(error) }
            let stream = connector.stream(request: request)
            do {
                for try await _ in stream { XCTFail("Rejected media yielded an event.") }
                XCTFail("Expected media rejection.")
            } catch { assertUnsupportedMedia(error) }
        }
        XCTAssertEqual(lookups.value, 0)
    }

    func testClosedAndPrecancelledOperationsPreserveTheirErrors() async throws {
        let request = try contentRequest([.image(UniversalAiImageContent(mimeType: "image/png", data: Data([1])))])
        let closed = UniversalAiConnector()
        closed.close()
        do {
            _ = try await closed.respond(to: request)
            XCTFail("Expected closed rejection.")
        } catch let error as UniversalAiConnectorError { XCTAssertEqual(error.code, .invalidRequest) }
        do {
            for try await _ in closed.stream(request: request) { XCTFail("Closed stream yielded.") }
            XCTFail("Expected closed rejection.")
        } catch let error as UniversalAiConnectorError { XCTAssertEqual(error.code, .invalidRequest) }
        let connector = UniversalAiConnector()
        defer { connector.close() }
        let task = Task {
            withUnsafeCurrentTask { $0?.cancel() }
            do {
                _ = try await connector.respond(to: request)
                XCTFail("Expected cancellation.")
            } catch is CancellationError {} catch { XCTFail("Expected cancellation error.") }
            do {
                for try await _ in connector.stream(request: request) { XCTFail("Cancelled stream yielded.") }
                XCTFail("Expected cancellation.")
            } catch is CancellationError {} catch { XCTFail("Expected cancellation error.") }
        }
        await task.value
    }

    func testDescriptionsDebugAndMirrorRedactNestedPayloads() throws {
        let secret = "private-media-marker"
        let image = try UniversalAiImageContent(mimeType: "image/png", data: Data(secret.utf8))
        let audio = try UniversalAiAudioContent(mimeType: "audio/wav", data: Data(secret.utf8))
        let part = UniversalAiContentPart.text(secret)
        let input = try UniversalAiContentInput(role: .user, content: [part, .image(image), .audio(audio)])
        let request = try UniversalAiContentRequest(target: contentTarget(), input: [input])
        for value in [image as Any, audio, part, input, request] {
            XCTAssertFalse(String(describing: value).contains(secret))
            XCTAssertFalse(String(reflecting: value).contains(secret))
            XCTAssertTrue(Mirror(reflecting: value).children.isEmpty)
        }
        XCTAssertFalse(String(reflecting: [part, .image(image)]).contains(secret))
        XCTAssertTrue(try request.toJson().contains(secret))
    }
}

private func contentTarget(_ provider: String = "deterministic") -> UniversalAiTarget {
    UniversalAiTarget(providerId: UniversalAiProviderId(rawValue: provider), modelId: UniversalAiModelId(rawValue: "echo-v1"))
}

private func contentRequest(
    _ parts: [UniversalAiContentPart], target: UniversalAiTarget = contentTarget()
) throws -> UniversalAiContentRequest {
    try UniversalAiContentRequest(target: target, input: [UniversalAiContentInput(role: .user, content: parts)])
}

private func assertUnsupportedMedia(_ error: Error, file: StaticString = #filePath, line: UInt = #line) {
    guard let error = error as? UniversalAiConnectorError else {
        return XCTFail("Expected connector failure.", file: file, line: line)
    }
    XCTAssertEqual(error.category, .validation, file: file, line: line)
    XCTAssertEqual(error.code.rawValue, "unsupported_media", file: file, line: line)
    XCTAssertEqual(error.message, "Prepared media is not supported by the current connector paths.", file: file, line: line)
    XCTAssertFalse(String(reflecting: error).contains("private marker"), file: file, line: line)
}

private final class ContentLookupCounter: @unchecked Sendable {
    private let lock = NSLock()
    private var count = 0
    func increment() { lock.lock(); defer { lock.unlock() }; count += 1 }
    var value: Int { lock.lock(); defer { lock.unlock() }; return count }
}
