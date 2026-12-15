import Foundation
import UniversalAiConnectorBridge

/// Caller-prepared image bytes. MIME and dimension hints do not establish decoder safety.
/// Construction copies even no-copy `Data` storage; `data` returns a fresh snapshot.
public struct UniversalAiImageContent: Sendable, Equatable,
    CustomStringConvertible, CustomDebugStringConvertible, CustomReflectable
{
    public let mimeType: String
    public let width: Int?
    public let height: Int?
    private let storage: [UInt8]

    public init(
        mimeType: String,
        data: Data,
        width: Int? = nil,
        height: Int? = nil
    ) throws {
        try ContentValidation.media(data, supported: ["image/jpeg", "image/png"].contains(mimeType))
        guard (width == nil && height == nil) ||
            (width.map { (1...4096).contains($0) } == true &&
                height.map { (1...4096).contains($0) } == true)
        else {
            throw ContentValidation.failure("invalid_image_dimensions", width == nil || !(1...4096).contains(width!) ? "/width" : "/height")
        }
        self.mimeType = mimeType
        self.width = width
        self.height = height
        self.storage = Array(data)
    }

    public var data: Data { Data(storage) }
    public var byteCount: Int { storage.count }
    public var description: String { "UniversalAiImageContent(redacted)" }
    public var debugDescription: String { description }
    public var customMirror: Mirror { Mirror(self, children: [:]) }
}

/// Caller-prepared audio bytes. Duration is a host hint; no decoding or transcription occurs.
/// Construction copies even no-copy `Data` storage; `data` returns a fresh snapshot.
public struct UniversalAiAudioContent: Sendable, Equatable,
    CustomStringConvertible, CustomDebugStringConvertible, CustomReflectable
{
    public let mimeType: String
    public let durationMillis: Int64?
    private let storage: [UInt8]

    public init(mimeType: String, data: Data, durationMillis: Int64? = nil) throws {
        try ContentValidation.media(data, supported: ["audio/wav", "audio/mpeg"].contains(mimeType))
        guard durationMillis.map({ (1...60_000).contains($0) }) ?? true else {
            throw ContentValidation.failure("invalid_audio_duration", "/durationMillis")
        }
        self.mimeType = mimeType
        self.durationMillis = durationMillis
        self.storage = Array(data)
    }

    public var data: Data { Data(storage) }
    public var byteCount: Int { storage.count }
    public var description: String { "UniversalAiAudioContent(redacted)" }
    public var debugDescription: String { description }
    public var customMirror: Mirror { Mirror(self, children: [:]) }
}

/// An ordered content part. Text is validated when constructing its logical input.
public enum UniversalAiContentPart: Sendable, Equatable,
    CustomStringConvertible, CustomDebugStringConvertible, CustomReflectable
{
    case text(String)
    case image(UniversalAiImageContent)
    case audio(UniversalAiAudioContent)

    public var description: String { "UniversalAiContentPart(redacted)" }
    public var debugDescription: String { description }
    public var customMirror: Mirror { Mirror(self, children: [:]) }

    fileprivate var byteCount: Int {
        switch self {
        case let .text(text): return text.utf8.count
        case let .image(image): return image.byteCount
        case let .audio(audio): return audio.byteCount
        }
    }

    fileprivate var jsonValue: UniversalAiJsonValue {
        var fields: [String: UniversalAiJsonValue]
        switch self {
        case let .text(text):
            fields = ["type": .string("text"), "text": .string(text)]
        case let .image(image):
            fields = ["type": .string("image"), "mimeType": .string(image.mimeType),
                      "data": .string(image.data.base64EncodedString())]
            if let width = image.width, let height = image.height {
                fields["width"] = .number(UniversalAiJsonNumber(trustedRawValue: String(width)))
                fields["height"] = .number(UniversalAiJsonNumber(trustedRawValue: String(height)))
            }
        case let .audio(audio):
            fields = ["type": .string("audio"), "mimeType": .string(audio.mimeType),
                      "data": .string(audio.data.base64EncodedString())]
            if let duration = audio.durationMillis {
                fields["durationMillis"] = .number(UniversalAiJsonNumber(trustedRawValue: String(duration)))
            }
        }
        return .object(UniversalAiJsonObject(fields))
    }
}

/// One logical input. Part order is preserved; media is permitted only for the user role.
public struct UniversalAiContentInput: Sendable, Equatable,
    CustomStringConvertible, CustomDebugStringConvertible, CustomReflectable
{
    public let role: UniversalAiInputRole
    public let content: [UniversalAiContentPart]

    public init(role: UniversalAiInputRole, content: [UniversalAiContentPart]) throws {
        guard !content.isEmpty else { throw ContentValidation.failure("empty_content", "/content") }
        guard content.count <= 64 else {
            throw ContentValidation.failure("content_part_limit_exceeded", "/content")
        }
        var textBytes = 0
        for part in content {
            switch part {
            case let .text(text):
                guard ContentValidation.containsNonWhitespace(text) else {
                    throw ContentValidation.failure("blank_input_content", "/content")
                }
                textBytes += text.utf8.count
                guard textBytes <= 262_144 else {
                    throw ContentValidation.failure("input_content_too_large", "/content")
                }
            case .image, .audio:
                guard role == .user else {
                    throw ContentValidation.failure("unsupported_media_role", "/role")
                }
            }
        }
        do {
            try UniversalAiContractValidation.validateCapabilityToken(
                role.rawValue, code: "invalid_input_role", path: "/role"
            )
        } catch {
            throw ContentValidation.failure("invalid_input_role", "/role")
        }
        self.role = role
        self.content = content
    }

    public var description: String { "UniversalAiContentInput(redacted)" }
    public var debugDescription: String { description }
    public var customMirror: Mirror { Mirror(self, children: [:]) }
}

/// Typed request-family 2. Responses and stream events retain their V1 contracts.
/// Text parts concatenate inside each logical item without inserted separators.
/// Current connector paths reject all media before resolving credentials or dispatching.
public struct UniversalAiContentRequest: Sendable, Equatable,
    CustomStringConvertible, CustomDebugStringConvertible, CustomReflectable
{
    public static let currentContractVersion = "2"
    public var contractVersion: String { Self.currentContractVersion }
    public let target: UniversalAiTarget
    public let input: [UniversalAiContentInput]
    public let responseFormat: UniversalAiResponseFormat
    public let generation: UniversalAiGenerationParameters
    public let extensions: UniversalAiExtensions

    public init(
        target: UniversalAiTarget,
        input: [UniversalAiContentInput],
        responseFormat: UniversalAiResponseFormat = .plainText,
        generation: UniversalAiGenerationParameters = .default,
        extensions: UniversalAiExtensions = .empty
    ) throws {
        guard !input.isEmpty else { throw ContentValidation.failure("empty_input", "/input") }
        guard input.count <= 64 else {
            throw ContentValidation.failure("input_item_limit_exceeded", "/input")
        }
        guard input.reduce(0, { $0 + $1.content.count }) <= 64 else {
            throw ContentValidation.failure("content_part_limit_exceeded", "/input")
        }
        guard input.reduce(0, { total, item in total + item.content.reduce(0, { $0 + $1.byteCount }) }) <= 524_288 else {
            throw ContentValidation.failure("input_content_total_too_large", "/input")
        }
        self.target = target
        self.input = input
        self.responseFormat = responseFormat
        self.generation = generation
        self.extensions = extensions
        _ = try encoded()
    }

    /// Explicit media-bearing serialization. The caller owns the result and must not log it.
    public func toJson() throws -> String {
        let result = try encoded()
        guard let json = result.json else { throw ContentValidation.failure("invalid_content_request", "") }
        return json
    }

    /// Decodes with the canonical Kotlin codec, retaining exact extension number tokens.
    public static func fromJson(_ json: String) throws -> Self {
        let result = AppleContentContractCodec().decode(json: json)
        if let error = result.error { throw ContentValidation.codecFailure(error) }
        guard let metadata = result.metadata, let tree = result.input else {
            throw ContentValidation.failure("invalid_content_request", "")
        }
        let input = try tree.values.map { value -> UniversalAiContentInput in
            let fields = try ContentValidation.fields(value)
            let role = try ContentValidation.string(fields["role"])
            guard let parts = fields["content"] as? AppleBridgeJsonArray else {
                throw ContentValidation.failure("invalid_content_request", "")
            }
            return try UniversalAiContentInput(
                role: UniversalAiInputRole(rawValue: role),
                content: parts.values.map(ContentValidation.part)
            )
        }
        return try Self(
            target: UniversalAiConnector.map(metadata.target),
            input: input,
            responseFormat: UniversalAiResponseFormat(
                kind: UniversalAiResponseFormatKind(rawValue: metadata.responseFormat.kind),
                schema: metadata.responseFormat.schema.map {
                    UniversalAiStructuredOutputSchema(value: UniversalAiConnector.map($0))
                }
            ),
            generation: UniversalAiGenerationParameters(
                maxOutputTokens: metadata.generation.hasMaxOutputTokens ? Int(metadata.generation.maxOutputTokens) : nil,
                temperature: metadata.generation.hasTemperature ? metadata.generation.temperature : nil,
                topP: metadata.generation.hasTopP ? metadata.generation.topP : nil,
                stopSequences: metadata.generation.stopSequences
            ),
            extensions: UniversalAiConnector.map(metadata.extensions)
        )
    }

    public var description: String { "UniversalAiContentRequest(redacted)" }
    public var debugDescription: String { description }
    public var customMirror: Mirror { Mirror(self, children: [:]) }

    internal func textRequest() throws -> UniversalAiRequest {
        let textInput = try input.map { item in
            UniversalAiTextInput(role: item.role, content: try item.content.map { part in
                guard case let .text(text) = part else {
                    throw UniversalAiConnectorError(
                        trustedCategory: .validation,
                        code: UniversalAiErrorCode(trustedRawValue: "unsupported_media"),
                        message: "Prepared media is not supported by the current connector paths."
                    )
                }
                return text
            }.joined())
        }
        return UniversalAiRequest(target: target, input: textInput, responseFormat: responseFormat,
                                  generation: generation, extensions: extensions)
    }

    private func encoded() throws -> AppleBridgeContentCodecResult {
        // This V1 input is only a metadata carrier, never the actual request or dispatch input.
        let metadata = UniversalAiRequest(
            target: target, input: [UniversalAiTextInput(role: .user, content: "_")],
            responseFormat: responseFormat, generation: generation, extensions: extensions
        )
        try UniversalAiContractValidation.validateRequest(metadata)
        let tree = AppleBridgeJsonArray(values: input.map { item in
            UniversalAiJsonValue.object(UniversalAiJsonObject([
                "role": .string(item.role.rawValue),
                "content": .array(item.content.map(\.jsonValue)),
            ])).toBridge()
        })
        let result = AppleContentContractCodec().encode(metadata: metadata.toBridge(), input: tree)
        if let error = result.error { throw ContentValidation.codecFailure(error) }
        guard result.json != nil, result.metadata != nil, result.input != nil else {
            throw ContentValidation.failure("invalid_content_request", "")
        }
        return result
    }
}

private enum ContentValidation {
    static func containsNonWhitespace(_ text: String) -> Bool {
        text.unicodeScalars.contains { scalar in
            switch scalar.value {
            case 0x0009...0x000D, 0x001C...0x001F, 0x0020, 0x0085, 0x00A0, 0x1680,
                 0x2000...0x200A, 0x2028...0x2029, 0x202F, 0x205F, 0x3000:
                return false
            default:
                return true
            }
        }
    }

    static func failure(_ code: String, _ path: String) -> UniversalAiContractValidationError {
        UniversalAiContractValidationError(code: code, path: path, message: "Content request validation failed.")
    }

    static func media(_ data: Data, supported: Bool) throws {
        guard supported else { throw failure("unsupported_media_type", "/mimeType") }
        guard !data.isEmpty else { throw failure("empty_media", "/data") }
        guard data.count <= 262_144 else { throw failure("media_too_large", "/data") }
    }

    static func codecFailure(_ error: AppleBridgeError) -> UniversalAiContractValidationError {
        // The private canonical codec supplies fixed validation codes and structural paths only.
        // No upstream error, request text, media or arbitrary error payload is copied.
        let fields = error.metadata?.entries ?? []
        guard error.category == "validation", error.code == "invalid_request",
              let code = fields.first(where: { $0.name == "validationCode" })?.value as? AppleBridgeJsonString,
              let path = fields.first(where: { $0.name == "path" })?.value as? AppleBridgeJsonString else {
            return failure("invalid_content_request", "")
        }
        return failure(code.value, path.value)
    }

    static func fields(_ value: AppleBridgeJsonValue) throws -> [String: AppleBridgeJsonValue] {
        guard let object = value as? AppleBridgeJsonObject else { throw failure("invalid_content_request", "") }
        return Dictionary(uniqueKeysWithValues: object.entries.map { ($0.name, $0.value) })
    }

    static func string(_ value: AppleBridgeJsonValue?) throws -> String {
        guard let value = value as? AppleBridgeJsonString else { throw failure("invalid_content_request", "") }
        return value.value
    }

    static func integer(_ value: AppleBridgeJsonValue?) throws -> Int64? {
        guard let value else { return nil }
        guard let number = value as? AppleBridgeJsonNumber, let integer = Int64(number.rawValue) else {
            throw failure("invalid_content_request", "")
        }
        return integer
    }

    static func part(_ value: AppleBridgeJsonValue) throws -> UniversalAiContentPart {
        let fields = try fields(value)
        let kind = try string(fields["type"])
        if kind == "text" { return .text(try string(fields["text"])) }
        let mimeType = try string(fields["mimeType"])
        let encoded = try string(fields["data"])
        // The canonical codec has already bounded and validated base64 before this mapping.
        guard let data = Data(base64Encoded: encoded) else { throw failure("invalid_content_request", "") }
        switch kind {
        case "image":
            return .image(try UniversalAiImageContent(
                mimeType: mimeType, data: data,
                width: try integer(fields["width"]).map(Int.init),
                height: try integer(fields["height"]).map(Int.init)
            ))
        case "audio":
            return .audio(try UniversalAiAudioContent(
                mimeType: mimeType, data: data, durationMillis: try integer(fields["durationMillis"])
            ))
        default: throw failure("invalid_content_request", "")
        }
    }
}
