package com.myadidi.universalai.connector

import com.myadidi.universalai.connector.contract.ModelId
import com.myadidi.universalai.connector.contract.ProviderId
import com.myadidi.universalai.connector.contract.UniversalAiContentInput
import com.myadidi.universalai.connector.contract.UniversalAiContentPart
import com.myadidi.universalai.connector.contract.UniversalAiContentRequest
import com.myadidi.universalai.connector.contract.UniversalAiErrorCategory
import com.myadidi.universalai.connector.contract.UniversalAiException
import com.myadidi.universalai.connector.contract.UniversalAiInputRole
import com.myadidi.universalai.connector.contract.UniversalAiRequest
import com.myadidi.universalai.connector.contract.UniversalAiResponse
import com.myadidi.universalai.connector.contract.UniversalAiStreamEvent
import com.myadidi.universalai.connector.contract.UniversalAiTarget
import com.myadidi.universalai.connector.contract.UniversalAiTextInput
import com.myadidi.universalai.connector.contract.contractSemanticExceptionOrNull
import com.myadidi.universalai.connector.internal.ConnectorEngine
import com.myadidi.universalai.connector.internal.DeterministicConnectorEngine
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UniversalAiContentRequestTests {
    @Test
    fun preparedBytesAndInputListsAreDefensiveSnapshots() {
        val original = ByteArray(12) { it.toByte() }
        val image = UniversalAiContentPart.Image("image/png", original, 1, 2)
        val audio = UniversalAiContentPart.Audio("audio/wav", original, 20)
        original.fill(99)
        assertTrue(image.bytes.contentEquals(ByteArray(12) { it.toByte() }), "Image snapshot changed.")
        assertTrue(audio.bytes.contentEquals(ByteArray(12) { it.toByte() }), "Audio snapshot changed.")
        image.bytes.fill(88)
        audio.bytes.fill(88)
        assertTrue(image.bytes.contentEquals(audio.bytes), "Getter leaked mutable storage.")
        val parts = mutableListOf<UniversalAiContentPart>(image)
        val input = UniversalAiContentInput(UniversalAiInputRole.User, parts)
        parts.clear()
        val inputs = mutableListOf(input)
        val request = UniversalAiContentRequest(target, inputs)
        inputs.clear()
        assertEquals(1, request.input.single().content.size)
    }

    @Test
    fun versionedCodecPreservesOrderingAndNeverChangesV1() {
        val parts = listOf(
            UniversalAiContentPart.Text(" first "),
            UniversalAiContentPart.Image("image/png", ByteArray(8) { it.toByte() }, 2, 3),
            UniversalAiContentPart.Audio("audio/mpeg", ByteArray(9) { (it + 3).toByte() }, 1000),
            UniversalAiContentPart.Text("last\n"),
        )
        val request = contentRequest(parts)
        val encoded = request.toJson()
        assertTrue(UniversalAiContentRequest.fromJson(encoded) == request, "Content round trip failed.")
        val failure = assertFailsWith<SerializationException> { UniversalAiRequest.fromJson(encoded) }
        assertEquals("unsupported_contract_version", failure.contractSemanticExceptionOrNull()?.code)
        val old = UniversalAiRequest(target, listOf(UniversalAiTextInput(UniversalAiInputRole.User, "legacy")))
        assertEquals("1", old.contractVersion)
        assertEquals(old, UniversalAiRequest.fromJson(old.toJson()))
        assertEquals("2", request.contractVersion)
    }

    @Test
    fun codecRejectsAmbiguousSourcesKindsVersionsAndEncodingsWithoutEchoingValues() {
        val wire = contentRequest(listOf(UniversalAiContentPart.Image("image/png", byteArrayOf(7)))).toJson()
        val cases = listOf(
            wire.replace("\"contractVersion\":\"2\"", "\"contractVersion\":\"3\""),
            wire.replace("\"type\":\"image\"", "\"type\":\"unrecognized-private-kind\""),
            wire.replace("\"data\":\"Bw==\"", "\"data\":\"private-invalid-base64\""),
            wire.replace("\"mimeType\":", "\"url\":\"https://private.invalid/secret\",\"mimeType\":"),
            wire.replace("\"contractVersion\":\"2\"", "\"contractVersion\":\"2\",\"contractVersion\":\"2\""),
        )
        cases.forEach { candidate ->
            val failure = assertFailsWith<Exception> { UniversalAiContentRequest.fromJson(candidate) }
            val diagnostics = generateSequence(failure as Throwable?) { it.cause }.joinToString { it.toString() }
            assertFalse(diagnostics.contains("private"), "Decoder diagnostics echoed input.")
        }
    }

    @Test
    fun hintsAcceptMathematicalIntegersButNotStringOrFractionalValues() {
        val wire = contentRequest(listOf(UniversalAiContentPart.Image("image/png", byteArrayOf(1), 2, 3))).toJson()
        assertEquals(2, (UniversalAiContentRequest.fromJson(wire.replace("\"width\":2", "\"width\":2e0")).input.single().content.single() as UniversalAiContentPart.Image).width)
        listOf("\"2\"", "2.5", "null", "1e100").forEach { value ->
            assertFailsWith<Exception> { UniversalAiContentRequest.fromJson(wire.replace("\"width\":2", "\"width\":$value")) }
        }
    }

    @Test
    fun outOfRangeDurationHintsReportTheDurationCodeWhileNonIntegersStayMalformed() {
        val wire = contentRequest(listOf(UniversalAiContentPart.Audio("audio/wav", byteArrayOf(1), 1_000))).toJson()
        assertEquals(1_000L, (UniversalAiContentRequest.fromJson(wire).input.single().content.single() as UniversalAiContentPart.Audio).durationMillis)
        listOf("60001", "5000000000", "1e100", "-5000000000", "0").forEach { value ->
            val failure = assertFailsWith<Exception> { UniversalAiContentRequest.fromJson(wire.replace("\"durationMillis\":1000", "\"durationMillis\":$value")) }
            assertEquals("invalid_audio_duration", failure.contractSemanticExceptionOrNull()?.code, value)
        }
        listOf("\"1000\"", "2.5", "null", "true").forEach { value ->
            val failure = assertFailsWith<Exception> { UniversalAiContentRequest.fromJson(wire.replace("\"durationMillis\":1000", "\"durationMillis\":$value")) }
            assertEquals(null, failure.contractSemanticExceptionOrNull(), value)
        }
    }

    @Test
    fun constructorsRejectByteMimeRoleDimensionAndDurationViolations() {
        val unicodeBlank = assertFailsWith<IllegalArgumentException> {
            UniversalAiContentPart.Text("\u0085")
        }
        assertEquals("blank_input_content", unicodeBlank.contractSemanticExceptionOrNull()?.code)
        (0x001C..0x001F).forEach { codePoint ->
            val controlBlank = assertFailsWith<IllegalArgumentException> {
                UniversalAiContentPart.Text(codePoint.toChar().toString())
            }
            assertEquals("blank_input_content", controlBlank.contractSemanticExceptionOrNull()?.code)
        }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentPart.Image("image/unknown", byteArrayOf(1)) }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentPart.Audio("audio/unknown", byteArrayOf(1)) }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentPart.Image("image/png", byteArrayOf()) }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentPart.Audio("audio/wav", ByteArray(262_145)) }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentPart.Image("image/png", byteArrayOf(1), 1, null) }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentPart.Image("image/png", byteArrayOf(1), 4097, 1) }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentPart.Audio("audio/wav", byteArrayOf(1), 60_001) }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentInput(UniversalAiInputRole.System, listOf(UniversalAiContentPart.Image("image/png", byteArrayOf(1)))) }
        assertFailsWith<IllegalArgumentException> { UniversalAiContentInput(UniversalAiInputRole.User, emptyList()) }
    }

    @Test
    fun aggregateBudgetsIncludeTextMediaAndCombinedTextWithinOneInput() {
        val longText = UniversalAiContentPart.Text("x".repeat(200_000))
        assertFailsWith<IllegalArgumentException> { contentRequest(listOf(longText, longText)) }
        assertFailsWith<IllegalArgumentException> { contentRequest(List(65) { UniversalAiContentPart.Text("x") }) }
        val media = UniversalAiContentPart.Image("image/png", ByteArray(262_144))
        assertFailsWith<IllegalArgumentException> { contentRequest(listOf(media, media, UniversalAiContentPart.Text("x"))) }
        val exact = contentRequest(listOf(media, media))
        assertTrue(exact.toJson().encodeToByteArray().size <= 1_048_576)
    }

    @Test
    fun textPartsUseTheExistingResponseAndStreamPipelineExactly() = runTest {
        val connector = UniversalAiConnector()
        try {
            val request = contentRequest(listOf(UniversalAiContentPart.Text(" first "), UniversalAiContentPart.Text("second\n")))
            val old = UniversalAiRequest(target, listOf(UniversalAiTextInput(UniversalAiInputRole.User, " first second\n")))
            assertEquals(connector.respond(old), connector.respond(request))
            assertEquals(connector.stream(old).toList(), connector.stream(request).toList())
        } finally { connector.close() }
    }

    @Test
    fun responseAndRepeatedColdStreamRejectMediaBeforeTheEngineIsCalled() = runTest {
        val engine = CountingEngine()
        val connector = UniversalAiConnector(engine)
        try {
            listOf(
                UniversalAiContentPart.Image("image/png", byteArrayOf(1)),
                UniversalAiContentPart.Audio("audio/wav", byteArrayOf(1)),
            ).forEach { part ->
                val request = contentRequest(listOf(UniversalAiContentPart.Text("context"), part))
                assertUnsupported { connector.respond(request) }
                val flow = connector.stream(request)
                repeat(2) { assertUnsupported { flow.toList() } }
            }
            assertEquals(0, engine.calls)
        } finally { connector.close() }
    }

    @Test
    fun rejectedMediaNeverResolvesCredentialsOrCallsHttp() = runTest {
        var credentials = 0
        var transport = 0
        val mock = MockEngine { transport += 1; error("Unexpected transport dispatch.") }
        val configuration = UniversalAiConnectorConfiguration(listOf(
            UniversalAiProviderConfiguration(ProviderId.of("openai"), "https://provider.invalid/v1") {
                credentials += 1
                error("Unexpected credential lookup.")
            },
        ))
        val connector = UniversalAiConnector(configuration, mock)
        try {
            val request = UniversalAiContentRequest(
                UniversalAiTarget(ProviderId.of("openai"), ModelId.of("synthetic-model")),
                listOf(UniversalAiContentInput(UniversalAiInputRole.User, listOf(UniversalAiContentPart.Audio("audio/wav", byteArrayOf(1))))),
            )
            val snapshot = connector.mediaCapabilities(request.target, UniversalAiMediaHostReadiness.READY)
            assertTrue(connector.isCurrent(snapshot, request.target, UniversalAiMediaHostReadiness.READY))
            assertUnsupported { connector.respond(request) }
            assertUnsupported { connector.stream(request).toList() }
            assertEquals(0, credentials)
            assertEquals(0, transport)
        } finally { connector.close(); mock.close() }
    }

    @Test
    fun closedAndPrecancelledMediaCallsKeepExistingLifecycleSemantics() = runTest {
        val connector = UniversalAiConnector(CountingEngine())
        val request = contentRequest(listOf(UniversalAiContentPart.Image("image/png", byteArrayOf(1))))
        val flow = connector.stream(request)
        connector.close()
        assertEquals("invalid_request", assertFailsWith<UniversalAiException> { connector.respond(request) }.error.code.rawValue)
        assertEquals("invalid_request", assertFailsWith<UniversalAiException> { flow.toList() }.error.code.rawValue)
        val open = UniversalAiConnector(CountingEngine())
        try {
            val call = async(start = CoroutineStart.UNDISPATCHED) {
                coroutineContext.cancel()
                open.respond(request)
            }
            assertFailsWith<CancellationException> { call.await() }
            val stream = async(start = CoroutineStart.UNDISPATCHED) {
                coroutineContext.cancel()
                open.stream(request).toList()
            }
            assertFailsWith<CancellationException> { stream.await() }
        } finally { open.close() }
    }

    @Test
    fun standardDescriptionsAndFailuresDoNotIncludeContentOrEncodedData() = runTest {
        val marker = "sensitive-fixture-marker"
        val image = UniversalAiContentPart.Image("image/png", marker.encodeToByteArray())
        val request = contentRequest(listOf(UniversalAiContentPart.Text(marker), image))
        listOf(image.toString(), request.toString(), request.input.single().toString(), request.input.single().content.toString()).forEach {
            assertFalse(it.contains(marker))
            assertFalse(it.contains("c2Vuc2l0aXZl"))
        }
        val connector = UniversalAiConnector(CountingEngine())
        try { assertUnsupported { connector.respond(request) } } finally { connector.close() }
    }

    private suspend fun assertUnsupported(block: suspend () -> Unit) {
        val failure = assertFailsWith<UniversalAiException> { block() }
        assertEquals("unsupported_media", failure.error.code.rawValue)
        assertEquals(UniversalAiErrorCategory.Validation, failure.error.category)
        assertEquals("Prepared media is not supported by the current connector paths.", failure.message)
    }

    private fun contentRequest(parts: List<UniversalAiContentPart>) =
        UniversalAiContentRequest(target, listOf(UniversalAiContentInput(UniversalAiInputRole.User, parts)))

    private val target = UniversalAiTarget(ProviderId.of("deterministic"), ModelId.of("echo-v1"))

    private class CountingEngine : ConnectorEngine {
        var calls = 0
        private val delegate = DeterministicConnectorEngine()
        override suspend fun respond(request: UniversalAiRequest): UniversalAiResponse {
            calls += 1
            return delegate.respond(request)
        }
        override fun stream(request: UniversalAiRequest): Flow<UniversalAiStreamEvent> {
            calls += 1
            return delegate.stream(request)
        }
    }
}
