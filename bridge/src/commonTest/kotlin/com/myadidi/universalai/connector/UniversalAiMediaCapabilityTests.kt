package com.myadidi.universalai.connector

import com.myadidi.universalai.connector.contract.*
import com.myadidi.universalai.connector.internal.ConnectorEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class UniversalAiMediaCapabilityTests {
    private val target = UniversalAiTarget(ProviderId.of("fixture"), ModelId.of("selected"))

    @Test
    fun effectiveStateRequiresAllEvidenceAndKeepsUnknownAndNotReadyDistinct() {
        for (model in UniversalAiCapabilitySupportState.entries) {
            for (adapter in UniversalAiCapabilitySupportState.entries) {
                for (host in UniversalAiMediaHostReadiness.entries) {
                    val evidence = UniversalAiMediaCapabilityEvidence(model, adapter, host)
                    val expected = when {
                        model == UniversalAiCapabilitySupportState.UNSUPPORTED || adapter == UniversalAiCapabilitySupportState.UNSUPPORTED -> UniversalAiMediaCapabilityState.UNSUPPORTED
                        model == UniversalAiCapabilitySupportState.UNKNOWN || adapter == UniversalAiCapabilitySupportState.UNKNOWN -> UniversalAiMediaCapabilityState.UNKNOWN
                        host == UniversalAiMediaHostReadiness.NOT_READY -> UniversalAiMediaCapabilityState.NOT_READY
                        host == UniversalAiMediaHostReadiness.UNKNOWN -> UniversalAiMediaCapabilityState.UNKNOWN
                        else -> UniversalAiMediaCapabilityState.SUPPORTED
                    }
                    assertEquals(expected, evidence.state)
                }
            }
        }
    }

    @Test
    fun snapshotsBindClientConfigurationSelectionAndCurrentHostStateWithoutProbing() = runTest {
        val engine = CountingEngine()
        val first = UniversalAiConnector(engine)
        val second = UniversalAiConnector(engine)
        try {
            val snapshot = first.mediaCapabilities(target, UniversalAiMediaHostReadiness.READY)
            assertEquals(target, snapshot.target)
            listOf(snapshot.imageInput, snapshot.audioInput, snapshot.audioTranscription, snapshot.audioUnderstanding).forEach {
                assertEquals(UniversalAiCapabilitySupportState.UNKNOWN, it.modelEndpoint)
                assertEquals(UniversalAiCapabilitySupportState.UNSUPPORTED, it.connector)
                assertEquals(UniversalAiMediaCapabilityState.UNSUPPORTED, it.state)
            }
            assertTrue(first.isCurrent(snapshot, target, UniversalAiMediaHostReadiness.READY))
            assertFalse(second.isCurrent(snapshot, target, UniversalAiMediaHostReadiness.READY))
            assertFalse(first.isCurrent(snapshot, target.copy(modelId = ModelId.of("other")), UniversalAiMediaHostReadiness.READY))
            assertFalse(first.isCurrent(snapshot, target.copy(providerId = ProviderId.of("other")), UniversalAiMediaHostReadiness.READY))
            assertFalse(first.isCurrent(snapshot, target, UniversalAiMediaHostReadiness.NOT_READY))
            first.close()
            assertFalse(first.isCurrent(snapshot, target, UniversalAiMediaHostReadiness.READY))
            assertFailsWith<UniversalAiException> { first.mediaCapabilities(target) }
            assertEquals(0, engine.calls)
        } finally { first.close(); second.close() }
    }

    @Test
    fun responseAndStreamRecheckFreshEvidenceAndNeverDispatchUnknownOrNotReadyMedia() = runTest {
        val engine = CountingEngine()
        var current = UniversalAiMediaCapabilityEvidence(UniversalAiCapabilitySupportState.SUPPORTED,
            UniversalAiCapabilitySupportState.SUPPORTED, UniversalAiMediaHostReadiness.READY)
        val connector = UniversalAiConnector(engine) { _, _, _ -> current }
        val request = UniversalAiContentRequest(target, listOf(UniversalAiContentInput(UniversalAiInputRole.User,
            listOf(UniversalAiContentPart.Image("image/png", byteArrayOf(1))))))
        try {
            val cached = connector.mediaCapabilities(target, UniversalAiMediaHostReadiness.READY)
            assertEquals(UniversalAiMediaCapabilityState.SUPPORTED, cached.imageInput.state)
            listOf(
                UniversalAiMediaCapabilityEvidence(UniversalAiCapabilitySupportState.UNKNOWN, UniversalAiCapabilitySupportState.SUPPORTED, UniversalAiMediaHostReadiness.READY) to "media_capability_unknown",
                UniversalAiMediaCapabilityEvidence(UniversalAiCapabilitySupportState.SUPPORTED, UniversalAiCapabilitySupportState.SUPPORTED, UniversalAiMediaHostReadiness.NOT_READY) to "media_not_ready",
                UniversalAiMediaCapabilityEvidence(UniversalAiCapabilitySupportState.UNSUPPORTED, UniversalAiCapabilitySupportState.SUPPORTED, UniversalAiMediaHostReadiness.READY) to "unsupported_media",
            ).forEach { (evidence, code) ->
                current = evidence
                assertFalse(connector.isCurrent(cached, target, UniversalAiMediaHostReadiness.READY))
                assertEquals(code, assertFailsWith<UniversalAiException> { connector.respond(request) }.error.code.rawValue)
                assertEquals(code, assertFailsWith<UniversalAiException> { connector.stream(request).toList() }.error.code.rawValue)
                assertEquals(0, engine.calls)
            }
            current = UniversalAiMediaCapabilityEvidence(UniversalAiCapabilitySupportState.UNKNOWN,
                UniversalAiCapabilitySupportState.SUPPORTED, UniversalAiMediaHostReadiness.READY)
            val cold = connector.stream(request)
            current = UniversalAiMediaCapabilityEvidence(UniversalAiCapabilitySupportState.SUPPORTED,
                UniversalAiCapabilitySupportState.SUPPORTED, UniversalAiMediaHostReadiness.NOT_READY)
            assertEquals("media_not_ready", assertFailsWith<UniversalAiException> { cold.toList() }.error.code.rawValue)
            assertEquals(0, engine.calls)
        } finally { connector.close() }
    }

    @Test
    fun supportedEvidenceStillCannotLowerMediaIntoTheTextEngine() = runTest {
        val engine = CountingEngine()
        val supported = UniversalAiMediaCapabilityEvidence(UniversalAiCapabilitySupportState.SUPPORTED,
            UniversalAiCapabilitySupportState.SUPPORTED, UniversalAiMediaHostReadiness.READY)
        val connector = UniversalAiConnector(engine) { _, _, _ -> supported }
        val request = UniversalAiContentRequest(target, listOf(UniversalAiContentInput(UniversalAiInputRole.User,
            listOf(UniversalAiContentPart.Text("describe"), UniversalAiContentPart.Image("image/png", byteArrayOf(1))))))
        try {
            assertEquals(UniversalAiMediaCapabilityState.SUPPORTED, connector.mediaCapabilities(target, UniversalAiMediaHostReadiness.READY).imageInput.state)
            assertEquals("unsupported_media", assertFailsWith<UniversalAiException> { connector.respond(request) }.error.code.rawValue)
            assertEquals("unsupported_media", assertFailsWith<UniversalAiException> { connector.stream(request).toList() }.error.code.rawValue)
            assertEquals(0, engine.calls)
        } finally { connector.close() }
    }

    private class CountingEngine : ConnectorEngine {
        var calls = 0
        override suspend fun respond(request: UniversalAiRequest): UniversalAiResponse { calls++; error("Unexpected dispatch") }
        override fun stream(request: UniversalAiRequest): Flow<UniversalAiStreamEvent> = flow { calls++; error("Unexpected dispatch") }
    }
}
