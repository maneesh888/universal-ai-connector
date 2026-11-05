@file:OptIn(kotlin.experimental.ExperimentalObjCRefinement::class)

package com.myadidi.universalai.connector

import com.myadidi.universalai.connector.contract.UniversalAiCapabilitySupportState
import com.myadidi.universalai.connector.contract.UniversalAiTarget
import com.myadidi.universalai.connector.contract.UniversalAiError
import com.myadidi.universalai.connector.contract.UniversalAiErrorCategory
import com.myadidi.universalai.connector.contract.UniversalAiErrorCode
import com.myadidi.universalai.connector.contract.UniversalAiException
import com.myadidi.universalai.connector.contract.unsupportedMediaException
import kotlin.native.HiddenFromObjC

/** Whether the host can currently supply bounded, caller-prepared bytes. No capture permission is requested. */
@HiddenFromObjC
enum class UniversalAiMediaHostReadiness { READY, NOT_READY, UNKNOWN }

/** Separate tasks; transcription is not evidence of native audio understanding. */
@HiddenFromObjC
enum class UniversalAiMediaOperation { IMAGE_INPUT, AUDIO_INPUT, AUDIO_TRANSCRIPTION, AUDIO_UNDERSTANDING }

/** Effective operation state. Unknown support and temporary host unreadiness remain distinct. */
@HiddenFromObjC
enum class UniversalAiMediaCapabilityState { SUPPORTED, UNSUPPORTED, UNKNOWN, NOT_READY }

/** Evidence for one task using the prepared-bytes source form; this is not a provider-wide promise. */
@HiddenFromObjC
class UniversalAiMediaCapabilityEvidence internal constructor(
    val modelEndpoint: UniversalAiCapabilitySupportState,
    val connector: UniversalAiCapabilitySupportState,
    val hostReadiness: UniversalAiMediaHostReadiness,
) {
    val state: UniversalAiMediaCapabilityState
        get() = when {
            modelEndpoint == UniversalAiCapabilitySupportState.UNSUPPORTED ||
                connector == UniversalAiCapabilitySupportState.UNSUPPORTED -> UniversalAiMediaCapabilityState.UNSUPPORTED
            modelEndpoint == UniversalAiCapabilitySupportState.UNKNOWN ||
                connector == UniversalAiCapabilitySupportState.UNKNOWN -> UniversalAiMediaCapabilityState.UNKNOWN
            hostReadiness == UniversalAiMediaHostReadiness.NOT_READY -> UniversalAiMediaCapabilityState.NOT_READY
            hostReadiness == UniversalAiMediaHostReadiness.UNKNOWN -> UniversalAiMediaCapabilityState.UNKNOWN
            else -> UniversalAiMediaCapabilityState.SUPPORTED
        }
}

/**
 * Data-only selected-model snapshot. Endpoint, API and adapter configuration are immutable within
 * its owning client; a replacement client invalidates the scope. Hosts refresh after selection or
 * preparation/resource changes. A snapshot never authorizes dispatch and contains no endpoint URL.
 */
@HiddenFromObjC
class UniversalAiMediaCapabilitySnapshot internal constructor(
    val target: UniversalAiTarget,
    val hostReadiness: UniversalAiMediaHostReadiness,
    internal val owner: Any,
    evidence: (UniversalAiTarget, UniversalAiMediaOperation, UniversalAiMediaHostReadiness) -> UniversalAiMediaCapabilityEvidence,
) {
    val imageInput = evidence(target, UniversalAiMediaOperation.IMAGE_INPUT, hostReadiness)
    val audioInput = evidence(target, UniversalAiMediaOperation.AUDIO_INPUT, hostReadiness)
    val audioTranscription = evidence(target, UniversalAiMediaOperation.AUDIO_TRANSCRIPTION, hostReadiness)
    val audioUnderstanding = evidence(target, UniversalAiMediaOperation.AUDIO_UNDERSTANDING, hostReadiness)
    override fun toString(): String = "UniversalAiMediaCapabilitySnapshot(redacted)"
}

/** P10-A supplies no authoritative upstream media evidence and no installed media translator. */
internal fun currentMediaCapabilityEvidence(
    @Suppress("UNUSED_PARAMETER") target: UniversalAiTarget,
    @Suppress("UNUSED_PARAMETER") operation: UniversalAiMediaOperation,
    readiness: UniversalAiMediaHostReadiness,
): UniversalAiMediaCapabilityEvidence = UniversalAiMediaCapabilityEvidence(
    UniversalAiCapabilitySupportState.UNKNOWN,
    UniversalAiCapabilitySupportState.UNSUPPORTED,
    readiness,
)

internal fun UniversalAiMediaCapabilityEvidence.requireDispatchable() {
    val code = when (state) {
        UniversalAiMediaCapabilityState.SUPPORTED -> return
        UniversalAiMediaCapabilityState.UNSUPPORTED -> throw unsupportedMediaException()
        UniversalAiMediaCapabilityState.UNKNOWN -> "media_capability_unknown"
        UniversalAiMediaCapabilityState.NOT_READY -> "media_not_ready"
    }
    throw UniversalAiException(UniversalAiError(
        category = UniversalAiErrorCategory.Validation,
        code = UniversalAiErrorCode.of(code),
        message = "Prepared media capability requirements are not satisfied.",
    ))
}
