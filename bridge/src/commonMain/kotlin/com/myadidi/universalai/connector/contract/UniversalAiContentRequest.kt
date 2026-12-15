@file:OptIn(
    kotlin.experimental.ExperimentalObjCRefinement::class,
    kotlin.io.encoding.ExperimentalEncodingApi::class,
)

package com.myadidi.universalai.connector.contract

import com.myadidi.universalai.connector.contract.extension.Extensions
import com.myadidi.universalai.connector.contract.json.CanonicalJson
import com.myadidi.universalai.connector.contract.json.JsonNumberSemantics
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlin.io.encoding.Base64
import kotlin.native.HiddenFromObjC

/** Typed request-family 2. Released V1 text requests and result envelopes remain unchanged. */
@Serializable(with = UniversalAiContentRequestSerializer::class)
@HiddenFromObjC
class UniversalAiContentRequest(
    val target: UniversalAiTarget,
    input: List<UniversalAiContentInput>,
    val responseFormat: UniversalAiResponseFormat = UniversalAiResponseFormat.PlainText,
    val generation: UniversalAiGenerationParameters = UniversalAiGenerationParameters.Default,
    val extensions: Extensions = Extensions.Empty,
) {
    private val storedInput = snapshotInputs(input)

    val contractVersion: String
        get() = CONTENT_REQUEST_VERSION

    val input: List<UniversalAiContentInput>
        get() = storedInput.toList()

    init {
        contractRequire(
            storedInput.sumOf { it.parts().size } <= MAX_CONTENT_PARTS,
            "content_part_limit_exceeded",
            "/input",
        ) { "The request exceeds the supported total content-part bound." }
        contractRequire(
            storedInput.sumOf { item -> item.parts().sumOf { it.rawByteCount.toLong() } } <= MAX_CONTENT_TOTAL_BYTES,
            "input_content_total_too_large",
            "/input",
        ) { "The request exceeds the supported total content-byte bound." }
        // Enforce the complete envelope budget before a typed request can be dispatched.
        CanonicalJson.encode(serializer(), this)
    }

    /** Explicit media-bearing output. The caller owns this string and must not log it. */
    fun toJson(): String = CanonicalJson.encode(serializer(), this)

    internal fun inputs(): List<UniversalAiContentInput> = storedInput

    /** No media reaches the delivered text engine; failure contains no request values. */
    internal fun toTextRequest(): UniversalAiRequest {
        if (storedInput.any { item -> item.parts().any { it !is UniversalAiContentPart.Text } }) {
            throw unsupportedMediaException()
        }
        return UniversalAiRequest(
            target = target,
            input = storedInput.map { item ->
                UniversalAiTextInput(
                    role = item.role,
                    content = item.parts().joinToString("") { (it as UniversalAiContentPart.Text).text },
                )
            },
            responseFormat = responseFormat,
            generation = generation,
            extensions = extensions,
        )
    }

    override fun equals(other: Any?): Boolean =
        other is UniversalAiContentRequest && target == other.target && storedInput == other.storedInput &&
            responseFormat == other.responseFormat && generation == other.generation && extensions == other.extensions

    override fun hashCode(): Int =
        (((target.hashCode() * 31 + storedInput.hashCode()) * 31 + responseFormat.hashCode()) * 31 +
            generation.hashCode()) * 31 + extensions.hashCode()

    override fun toString(): String = "UniversalAiContentRequest(redacted)"

    companion object {
        fun fromJson(json: String): UniversalAiContentRequest = CanonicalJson.decode(serializer(), json)
    }
}

internal const val CONTENT_REQUEST_VERSION = "2"
internal const val MAX_CONTENT_INPUTS = 64

internal fun unsupportedMediaException(): UniversalAiException =
    UniversalAiException(
        UniversalAiError(
            category = UniversalAiErrorCategory.Validation,
            code = UniversalAiErrorCode.of("unsupported_media"),
            message = "Prepared media is not supported by the current connector paths.",
        ),
    )

private fun snapshotInputs(input: List<UniversalAiContentInput>): List<UniversalAiContentInput> {
    contractRequire(input.isNotEmpty(), "empty_input", "/input") { "A request must contain input." }
    contractRequire(input.size <= MAX_CONTENT_INPUTS, "input_item_limit_exceeded", "/input") {
        "The request exceeds the supported input-item bound."
    }
    return input.toList()
}

internal object UniversalAiContentRequestSerializer : KSerializer<UniversalAiContentRequest> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

    override fun serialize(encoder: Encoder, value: UniversalAiContentRequest) {
        val json = encoder as? JsonEncoder ?: throw SerializationException("Content requests support JSON only.")
        val members = linkedMapOf<String, JsonElement>(
            "contractVersion" to JsonPrimitive(CONTENT_REQUEST_VERSION),
            "target" to CanonicalJson.format.encodeToJsonElement(UniversalAiTarget.serializer(), value.target),
            "input" to JsonArray(value.inputs().map { item ->
                JsonObject(
                    mapOf(
                        "role" to JsonPrimitive(item.role.rawValue),
                        "content" to JsonArray(item.parts().map(::encodePart)),
                    ),
                )
            }),
        )
        if (value.responseFormat != UniversalAiResponseFormat.PlainText) {
            members["responseFormat"] = CanonicalJson.format.encodeToJsonElement(UniversalAiResponseFormat.serializer(), value.responseFormat)
        }
        if (value.generation != UniversalAiGenerationParameters.Default) {
            members["generation"] = CanonicalJson.format.encodeToJsonElement(UniversalAiGenerationParameters.serializer(), value.generation)
        }
        if (!value.extensions.isEmpty) {
            members["extensions"] = CanonicalJson.format.encodeToJsonElement(Extensions.serializer(), value.extensions)
        }
        json.encodeJsonElement(JsonObject(members))
    }

    override fun deserialize(decoder: Decoder): UniversalAiContentRequest {
        val json = decoder as? JsonDecoder ?: throw SerializationException("Content requests support JSON only.")
        val root = json.decodeJsonElement() as? JsonObject ?: malformedContent()
        contractRequire(root.string("contractVersion") == CONTENT_REQUEST_VERSION, "unsupported_contract_version", "/contractVersion") {
            "This decoder supports only typed request-family 2."
        }
        val input = root.array("input")
        contractRequire(input.isNotEmpty(), "empty_input", "/input") { "A request must contain input." }
        contractRequire(input.size <= MAX_CONTENT_INPUTS, "input_item_limit_exceeded", "/input") {
            "The request input count is outside the supported bound."
        }
        return UniversalAiContentRequest(
            target = decodeSemanticComponent("/target") {
                CanonicalJson.format.decodeFromJsonElement(UniversalAiTarget.serializer(), root.required("target"))
            },
            input = input.mapIndexed { index, element ->
                decodeSemanticComponent("/input/$index") {
                    val item = element as? JsonObject ?: malformedContent()
                    val parts = item.array("content")
                    contractRequire(parts.isNotEmpty(), "empty_content", "/content") { "An input must contain content." }
                    contractRequire(parts.size <= MAX_CONTENT_PARTS, "content_part_limit_exceeded", "/content") {
                        "The input content count is outside the supported bound."
                    }
                    UniversalAiContentInput(
                        role = UniversalAiInputRole.of(item.string("role")),
                        content = parts.mapIndexed { partIndex, part ->
                            decodeSemanticComponent("/content/$partIndex") { decodePart(part) }
                        },
                    )
                }
            },
            responseFormat = root.optional("responseFormat")?.let {
                decodeSemanticComponent("/responseFormat") {
                    CanonicalJson.format.decodeFromJsonElement(UniversalAiResponseFormat.serializer(), it)
                }
            } ?: UniversalAiResponseFormat.PlainText,
            generation = root.optional("generation")?.let {
                decodeSemanticComponent("/generation") {
                    CanonicalJson.format.decodeFromJsonElement(UniversalAiGenerationParameters.serializer(), it)
                }
            } ?: UniversalAiGenerationParameters.Default,
            extensions = root.optional("extensions")?.let {
                decodeSemanticComponent("/extensions") {
                    CanonicalJson.format.decodeFromJsonElement(Extensions.serializer(), it)
                }
            } ?: Extensions.Empty,
        )
    }
}

private fun encodePart(part: UniversalAiContentPart): JsonObject {
    val fields = linkedMapOf<String, JsonElement>()
    when (part) {
        is UniversalAiContentPart.Text -> {
            fields["type"] = JsonPrimitive("text")
            fields["text"] = JsonPrimitive(part.text)
        }
        is UniversalAiContentPart.Image -> {
            fields["type"] = JsonPrimitive("image")
            fields["mimeType"] = JsonPrimitive(part.mimeType)
            fields["data"] = JsonPrimitive(part.encodedBytes())
            part.width?.let { fields["width"] = JsonPrimitive(it) }
            part.height?.let { fields["height"] = JsonPrimitive(it) }
        }
        is UniversalAiContentPart.Audio -> {
            fields["type"] = JsonPrimitive("audio")
            fields["mimeType"] = JsonPrimitive(part.mimeType)
            fields["data"] = JsonPrimitive(part.encodedBytes())
            part.durationMillis?.let { fields["durationMillis"] = JsonPrimitive(it) }
        }
    }
    return JsonObject(fields)
}

private fun decodePart(element: JsonElement): UniversalAiContentPart {
    val part = element as? JsonObject ?: malformedContent()
    return when (part.string("type")) {
        "text" -> UniversalAiContentPart.Text(part.string("text"))
        "image" -> {
            rejectReferences(part)
            UniversalAiContentPart.Image(
                mimeType = part.string("mimeType"),
                bytes = decodeBytes(part.string("data")),
                width = part.optionalInt("width"),
                height = part.optionalInt("height"),
            )
        }
        "audio" -> {
            rejectReferences(part)
            UniversalAiContentPart.Audio(
                mimeType = part.string("mimeType"),
                bytes = decodeBytes(part.string("data")),
                durationMillis = part.optionalDurationMillis(),
            )
        }
        else -> throw semanticSerializationException("unsupported_content_kind", "/type", "The content kind is not supported.")
    }
}

private fun rejectReferences(part: JsonObject) {
    val reserved = listOf("source", "url", "uri", "path", "fileId", "file_id")
    val reference = reserved.firstOrNull { it in part } ?: return
    throw semanticSerializationException("unsupported_media_source", "/$reference", "Only prepared inline media is supported.")
}

private fun decodeBytes(encoded: String): ByteArray {
    contractRequire(encoded.length <= ((MAX_MEDIA_PART_BYTES + 2) / 3) * 4, "media_too_large", "/data") {
        "Encoded media exceeds the supported byte bound."
    }
    val decoded = try {
        Base64.Default.decode(encoded)
    } catch (_: IllegalArgumentException) {
        throw semanticSerializationException("invalid_media_encoding", "/data", "Media encoding is invalid.")
    }
    contractRequire(Base64.Default.encode(decoded) == encoded, "invalid_media_encoding", "/data") {
        "Media must use canonical padded base64 encoding."
    }
    return decoded
}

private fun JsonObject.required(name: String): JsonElement =
    this[name]?.takeUnless { it === JsonNull } ?: malformedContent()

private fun JsonObject.optional(name: String): JsonElement? =
    this[name]?.also { if (it === JsonNull) malformedContent() }

private fun JsonObject.string(name: String): String {
    val value = required(name) as? JsonPrimitive ?: malformedContent()
    if (!value.isString) malformedContent()
    return value.content
}

private fun JsonObject.array(name: String): JsonArray = required(name) as? JsonArray ?: malformedContent()

private fun JsonObject.optionalInt(name: String): Int? = optional(name)?.let {
    val number = it as? JsonPrimitive ?: malformedContent()
    if (number.isString) malformedContent()
    JsonNumberSemantics.toExactIntOrNull(number.content) ?: malformedContent()
}

/**
 * Reads the optional audio duration hint. A mathematical integer outside the `Int` range is mapped
 * to an out-of-range sentinel so the constructor reports `invalid_audio_duration` instead of a
 * generic malformed-content failure; strings, fractions and non-numbers remain malformed.
 */
private fun JsonObject.optionalDurationMillis(): Long? = optional("durationMillis")?.let {
    val number = it as? JsonPrimitive ?: malformedContent()
    if (number.isString) malformedContent()
    JsonNumberSemantics.toExactIntOrNull(number.content)?.toLong()
        ?: if (JsonNumberSemantics.isMathematicalInteger(number.content)) Long.MAX_VALUE else malformedContent()
}

private fun malformedContent(): Nothing = throw SerializationException("Typed request content is malformed.")
