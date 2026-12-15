package com.myadidi.universalai.connector.contract

internal fun String.contractUtf8Size(): Int = encodeToByteArray().size

/** Fixed blank-text semantics for safe V1 lowering on every target. */
internal fun String.containsContractNonWhitespace(): Boolean = any { !it.isContractWhitespace() }

private fun Char.isContractWhitespace(): Boolean =
    when (code) {
        in 0x0009..0x000D,
        in 0x001C..0x001F,
        0x0020,
        0x0085,
        0x00A0,
        0x1680,
        in 0x2000..0x200A,
        in 0x2028..0x2029,
        0x202F,
        0x205F,
        0x3000,
        -> true
        else -> false
    }

internal fun String.isWellFormedContractUnicode(): Boolean {
    var index = 0
    while (index < length) {
        val codeUnit = this[index].code
        when (codeUnit) {
            in HIGH_SURROGATE_START..HIGH_SURROGATE_END -> {
                if (index + 1 >= length) {
                    return false
                }
                val followingCodeUnit = this[index + 1].code
                if (followingCodeUnit !in LOW_SURROGATE_START..LOW_SURROGATE_END) {
                    return false
                }
                index += 2
            }

            in LOW_SURROGATE_START..LOW_SURROGATE_END -> return false
            else -> index += 1
        }
    }
    return true
}

internal fun Char.isContractControlCharacter(): Boolean =
    code in 0x00..0x1F || code == 0x7F

internal fun Char.isUnsafeErrorMessageCharacter(): Boolean =
    isContractControlCharacter() ||
        code in 0x80..0x9F ||
        code == 0x061C ||
        code in 0x200E..0x200F ||
        code in 0x2028..0x202E ||
        code in 0x2066..0x2069

private const val HIGH_SURROGATE_START: Int = 0xD800
private const val HIGH_SURROGATE_END: Int = 0xDBFF
private const val LOW_SURROGATE_START: Int = 0xDC00
private const val LOW_SURROGATE_END: Int = 0xDFFF
