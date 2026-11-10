@file:OptIn(
    kotlin.experimental.ExperimentalObjCRefinement::class,
    kotlin.io.encoding.ExperimentalEncodingApi::class,
)

package com.myadidi.universalai.connector.contract

import kotlin.io.encoding.Base64
import kotlin.native.HiddenFromObjC

/** One prepared content part. Media bytes are opaque; declared metadata is not decoder proof. */
@HiddenFromObjC
sealed class UniversalAiContentPart {
    internal abstract val rawByteCount: Int

    /** Text is preserved exactly, including leading/trailing whitespace. */
    @HiddenFromObjC
    data class Text(val text: String) : UniversalAiContentPart() {
        init {
            contractRequire(text.length <= MAX_INPUT_CONTENT_BYTES, "input_content_too_large", "/text") {
                "Text exceeds the supported byte bound."
            }
            contractRequire(text.isWellFormedContractUnicode(), "invalid_input_content", "/text") {
                "Text must contain well-formed Unicode."
            }
            contractRequire(text.containsContractNonWhitespace(), "blank_input_content", "/text") {
                "Text must contain a non-whitespace character."
            }
            contractRequire(text.contractUtf8Size() <= MAX_INPUT_CONTENT_BYTES, "input_content_too_large", "/text") {
                "Text exceeds the supported byte bound."
            }
        }

        override val rawByteCount: Int
            get() = text.contractUtf8Size()

        override fun toString(): String = "UniversalAiContentPart.Text(redacted)"
    }

    /** Prepared image data; construction copies bytes and access returns a fresh snapshot. */
    @HiddenFromObjC
    class Image(
        val mimeType: String,
        bytes: ByteArray,
        val width: Int? = null,
        val height: Int? = null,
    ) : UniversalAiContentPart() {
        private val storedBytes = snapshotMedia(bytes, mimeType in IMAGE_MIME_TYPES)

        init {
            contractRequire(
                (width == null && height == null) ||
                    (width != null && height != null && width in 1..MAX_MEDIA_DIMENSION &&
                        height in 1..MAX_MEDIA_DIMENSION),
                "invalid_image_dimensions",
                if (width == null || width !in 1..MAX_MEDIA_DIMENSION) "/width" else "/height",
            ) { "Image dimensions must both be absent or within the supported bounds." }
        }

        val bytes: ByteArray
            get() = storedBytes.copyOf()

        override val rawByteCount: Int
            get() = storedBytes.size

        internal fun encodedBytes(): String = Base64.Default.encode(storedBytes)

        override fun equals(other: Any?): Boolean =
            other is Image && mimeType == other.mimeType && width == other.width &&
                height == other.height && storedBytes.contentEquals(other.storedBytes)

        override fun hashCode(): Int =
            (((mimeType.hashCode() * 31 + (width ?: 0)) * 31 + (height ?: 0)) * 31) +
                storedBytes.contentHashCode()

        override fun toString(): String = "UniversalAiContentPart.Image(redacted)"
    }

    /** Prepared recorded audio. No decoding, transcription or duration verification is implied. */
    @HiddenFromObjC
    class Audio(
        val mimeType: String,
        bytes: ByteArray,
        val durationMillis: Long? = null,
    ) : UniversalAiContentPart() {
        private val storedBytes = snapshotMedia(bytes, mimeType in AUDIO_MIME_TYPES)

        init {
            contractRequire(
                durationMillis == null || durationMillis in 1..MAX_AUDIO_DURATION_MILLIS,
                "invalid_audio_duration",
                "/durationMillis",
            ) { "Audio duration must be absent or within the supported bound." }
        }

        val bytes: ByteArray
            get() = storedBytes.copyOf()

        override val rawByteCount: Int
            get() = storedBytes.size

        internal fun encodedBytes(): String = Base64.Default.encode(storedBytes)

        override fun equals(other: Any?): Boolean =
            other is Audio && mimeType == other.mimeType && durationMillis == other.durationMillis &&
                storedBytes.contentEquals(other.storedBytes)

        override fun hashCode(): Int =
            (mimeType.hashCode() * 31 + (durationMillis?.hashCode() ?: 0)) * 31 +
                storedBytes.contentHashCode()

        override fun toString(): String = "UniversalAiContentPart.Audio(redacted)"
    }
}

/** One logical input with ordered typed content. Only user inputs may contain prepared media. */
@HiddenFromObjC
class UniversalAiContentInput(
    val role: UniversalAiInputRole,
    content: List<UniversalAiContentPart>,
) {
    private val storedContent = snapshotParts(content)

    init {
        contractRequire(
            storedContent.filterIsInstance<UniversalAiContentPart.Text>().sumOf { it.rawByteCount.toLong() } <= MAX_INPUT_CONTENT_BYTES,
            "input_content_too_large",
            "/content",
        ) { "The combined text in one input exceeds the supported byte bound." }
        contractRequire(
            role == UniversalAiInputRole.User || storedContent.all { it is UniversalAiContentPart.Text },
            "unsupported_media_role",
            "/role",
        ) { "Prepared media is supported only in user inputs." }
    }

    val content: List<UniversalAiContentPart>
        get() = storedContent.toList()

    internal fun parts(): List<UniversalAiContentPart> = storedContent

    override fun equals(other: Any?): Boolean =
        other is UniversalAiContentInput && role == other.role && storedContent == other.storedContent

    override fun hashCode(): Int = role.hashCode() * 31 + storedContent.hashCode()

    override fun toString(): String = "UniversalAiContentInput(redacted)"
}

internal const val MAX_CONTENT_PARTS = 64
internal const val MAX_MEDIA_PART_BYTES = 262_144
internal const val MAX_CONTENT_TOTAL_BYTES = 524_288L
internal const val MAX_MEDIA_DIMENSION = 4096
internal const val MAX_AUDIO_DURATION_MILLIS = 60_000L
internal val IMAGE_MIME_TYPES = setOf("image/jpeg", "image/png")
internal val AUDIO_MIME_TYPES = setOf("audio/wav", "audio/mpeg")

private fun snapshotMedia(bytes: ByteArray, supportedMime: Boolean): ByteArray {
    contractRequire(supportedMime, "unsupported_media_type", "/mimeType") {
        "The declared media type is not supported."
    }
    contractRequire(bytes.isNotEmpty(), "empty_media", "/data") { "Prepared media must not be empty." }
    contractRequire(bytes.size <= MAX_MEDIA_PART_BYTES, "media_too_large", "/data") {
        "Prepared media exceeds the supported byte bound."
    }
    return bytes.copyOf()
}

private fun snapshotParts(content: List<UniversalAiContentPart>): List<UniversalAiContentPart> {
    contractRequire(content.isNotEmpty(), "empty_content", "/content") {
        "An input must contain at least one content part."
    }
    contractRequire(content.size <= MAX_CONTENT_PARTS, "content_part_limit_exceeded", "/content") {
        "An input exceeds the supported content-part bound."
    }
    return content.toList()
}
