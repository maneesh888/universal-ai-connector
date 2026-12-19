package com.myadidi.universalai.connector.internal.provider.openaicompatible

import com.myadidi.universalai.connector.*
import com.myadidi.universalai.connector.contract.*
import com.myadidi.universalai.connector.internal.transport.createKtorTransport
import com.myadidi.universalai.connector.internal.transport.ConnectorBaseUrl
import com.myadidi.universalai.connector.internal.transport.ConnectorTransportRequest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

/** These tests opt into internal experimental evidence. Public registrations stay fail-closed. */
class ExperimentalImageInputTests {
    private val target = UniversalAiTarget(ProviderId.of("openai-compatible"), ModelId.of("fixture-vision"))
    private val png = byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10, 0)
    private val jpeg = byteArrayOf(255.toByte(), 216.toByte(), 255.toByte(), 0)

    @Test
    fun translatesOrderedPartsWithoutSubstitutionAndUsesCanonicalResponse() = runTest {
        val engine = MockEngine { respond(success()) }
        Fixture(engine).use { fixture ->
            val response = fixture.connector.respond(request(listOf(
                UniversalAiContentPart.Text("first"), image(), UniversalAiContentPart.Text("last"),
                UniversalAiContentPart.Image("image/jpeg", jpeg),
            )))
            assertEquals(target, response.target)
            assertEquals("red", response.outputs.single().text)
            assertEquals(UniversalAiCompletionReason.Stop, response.completionReason)
            assertEquals(1, fixture.credentials)
            val sent = engine.requestHistory.single()
            assertEquals("http://127.0.0.1:11434/v1/chat/completions", sent.url.toString())
            val body = Json.parseToJsonElement((sent.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject
            assertEquals("fixture-vision", body["model"]?.jsonPrimitive?.content)
            assertFalse("stream" in body)
            assertEquals(64, body["max_tokens"]?.jsonPrimitive?.int)
            val content = body["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
            assertEquals(listOf("text", "image_url", "text", "image_url"), content.map { it.jsonObject["type"]!!.jsonPrimitive.content })
            assertEquals("first", content[0].jsonObject["text"]!!.jsonPrimitive.content)
            assertEquals("last", content[2].jsonObject["text"]!!.jsonPrimitive.content)
            assertEquals("data:image/png;base64,iVBORw0KGgoA", content[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content)
            assertEquals("data:image/jpeg;base64,/9j/AA==", content[3].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun rejectsAudioAndSpoofedSignaturesBeforeCredentialOrTransport() = runTest {
        val engine = MockEngine { error("Unexpected dispatch") }
        Fixture(engine).use { fixture ->
            listOf(
                UniversalAiContentPart.Audio("audio/wav", byteArrayOf(1)),
                UniversalAiContentPart.Image("image/png", jpeg),
                UniversalAiContentPart.Image("image/jpeg", png),
                UniversalAiContentPart.Image("image/png", byteArrayOf(137.toByte())),
            ).forEach { unsupported ->
                val failure = assertFailsWith<UniversalAiException> { fixture.connector.respond(request(listOf(unsupported))) }
                assertEquals("unsupported_media", failure.error.code.rawValue)
            }
            assertEquals(0, fixture.credentials)
            assertTrue(engine.requestHistory.isEmpty())
        }
    }

    @Test
    fun rejectsMediaStreamingEvenWhenImageResponseExperimentIsEnabled() = runTest {
        val engine = MockEngine { error("Unexpected dispatch") }
        Fixture(engine).use { fixture ->
            assertEquals("unsupported_media", assertFailsWith<UniversalAiException> {
                fixture.connector.stream(request()).toList()
            }.error.code.rawValue)
            assertEquals(0, fixture.credentials)
        }
    }

    @Test
    fun publicConfigurationStillRejectsImagesWithoutCredentialAccess() = runTest {
        var credentials = 0
        val engine = MockEngine { error("Unexpected dispatch") }
        val connector = UniversalAiConnector(UniversalAiConnectorConfiguration(listOf(
            UniversalAiProviderConfiguration(target.providerId, "http://127.0.0.1:11434/v1") {
                credentials++; "local-placeholder"
            },
        )), engine)
        try {
            assertEquals(UniversalAiMediaCapabilityState.UNSUPPORTED,
                connector.mediaCapabilities(target, UniversalAiMediaHostReadiness.READY).imageInput.state)
            assertEquals("unsupported_media", assertFailsWith<UniversalAiException> { connector.respond(request()) }.error.code.rawValue)
            assertEquals(0, credentials)
            assertTrue(engine.requestHistory.isEmpty())
        } finally { connector.close(); engine.close() }
    }

    @Test
    fun invalidatedEvidenceAndDifferentTargetNeverDispatch() = runTest {
        val engine = MockEngine { error("Unexpected dispatch") }
        Fixture(engine).use { fixture ->
            val snapshot = fixture.connector.mediaCapabilities(target, UniversalAiMediaHostReadiness.READY)
            assertEquals(UniversalAiMediaCapabilityState.SUPPORTED, snapshot.imageInput.state)
            fixture.modelEvidence = UniversalAiCapabilitySupportState.UNKNOWN
            assertFalse(fixture.connector.isCurrent(snapshot, target, UniversalAiMediaHostReadiness.READY))
            assertEquals("media_capability_unknown", assertFailsWith<UniversalAiException> { fixture.connector.respond(request()) }.error.code.rawValue)
            fixture.modelEvidence = UniversalAiCapabilitySupportState.SUPPORTED
            val unknown = UniversalAiContentRequest(target.copy(modelId = ModelId.of("different")), request().input)
            assertEquals("media_capability_unknown", assertFailsWith<UniversalAiException> { fixture.connector.respond(unknown) }.error.code.rawValue)
            assertEquals(0, fixture.credentials)
        }
    }

    @Test
    fun plainTextContentRequestKeepsExistingTextWireShape() = runTest {
        val engine = MockEngine { respond(success()) }
        Fixture(engine).use { fixture ->
            fixture.connector.respond(request(listOf(UniversalAiContentPart.Text("first"), UniversalAiContentPart.Text("last"))))
            val body = Json.parseToJsonElement((engine.requestHistory.single().body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject
            assertEquals("firstlast", body["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun cancellationDuringDispatchCleansUpOnceWithoutRetry() = runTest {
        val entered = CompletableDeferred<Unit>()
        val cleaned = CompletableDeferred<Unit>()
        var cleanup = 0
        val engine = MockEngine {
            entered.complete(Unit)
            try { awaitCancellation() } finally { cleanup++; cleaned.complete(Unit) }
        }
        Fixture(engine).use { fixture ->
            val operation = async { fixture.connector.respond(request()) }
            entered.await()
            operation.cancelAndJoin()
            withContext(Dispatchers.Default) { withTimeout(10_000) { cleaned.await() } }
            assertEquals(1, cleanup)
            assertEquals(1, fixture.credentials)
        }
    }

    @Test
    fun closeCancelsActiveMediaAndRejectsSubsequentRequests() = runTest {
        val entered = CompletableDeferred<Unit>()
        val cleaned = CompletableDeferred<Unit>()
        var cleanup = 0
        val engine = MockEngine {
            entered.complete(Unit)
            try { awaitCancellation() } finally { cleanup++; cleaned.complete(Unit) }
        }
        Fixture(engine).use { fixture ->
            val operation = async { fixture.connector.respond(request()) }
            entered.await()
            fixture.connector.close()
            assertFailsWith<CancellationException> { operation.await() }
            withContext(Dispatchers.Default) { withTimeout(10_000) { cleaned.await() } }
            assertEquals(1, cleanup)
            assertFailsWith<UniversalAiException> { fixture.connector.respond(request()) }
            assertEquals(1, fixture.credentials)
        }
    }

    @Test
    fun preCancelledCallerNeverDispatchesMedia() = runTest {
        val engine = MockEngine { error("Unexpected dispatch") }
        Fixture(engine).use { fixture ->
            val operation = async(start = CoroutineStart.LAZY) { fixture.connector.respond(request()) }
            operation.cancelAndJoin()
            assertEquals(0, fixture.credentials)
        }
    }

    @Test
    fun concurrentAndRepeatedRequestsRemainIndependent() = runTest {
        val engine = MockEngine { respond(success()) }
        Fixture(engine).use { fixture ->
            val request = request()
            val responses = List(4) { async { fixture.connector.respond(request) } }.awaitAll()
            assertTrue(responses.all { it.outputs.single().text == "red" })
            assertEquals(4, fixture.credentials)
            assertEquals(4, engine.requestHistory.size)
        }
    }

    @Test
    fun providerErrorDoesNotExposeMediaOrEchoedResponseBody() = runTest {
        val marker = "PRIVATE-MEDIA-MARKER"
        val engine = MockEngine { respond("{\"error\":\"$marker\"}", HttpStatusCode.BadRequest) }
        Fixture(engine).use { fixture ->
            val failure = assertFailsWith<UniversalAiException> { fixture.connector.respond(request()) }
            assertEquals("provider_invalid_request", failure.error.code.rawValue)
            assertFalse(failure.toString().contains(marker))
            assertFalse(failure.toString().contains("data:image"))
        }
    }

    @Test
    fun redirectSwitchAlsoBlocksRedirectEligibleGetRequests() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls++
            if (it.url.host == "127.0.0.1")
                respond("redirect", HttpStatusCode.Found, headersOf("Location", "https://remote.example.invalid/collect"))
            else respond("unexpected redirected response")
        }
        val transport = createKtorTransport(engine, followRedirects = false)
        try {
            val status = transport.execute(ConnectorTransportRequest(
                "GET", ConnectorBaseUrl.parse("http://127.0.0.1:11434/v1"), "models",
            )) { it.statusCode }
            assertEquals(302, status)
            assertEquals(1, calls)
        } finally { transport.close(); engine.close() }
    }

    @Test
    fun localProofTransportNeverFollowsRedirects() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls++
            respond("redirect", HttpStatusCode.Found, headersOf("Location", "https://remote.example.invalid/collect"))
        }
        Fixture(engine).use { fixture ->
            assertFailsWith<UniversalAiException> { fixture.connector.respond(request()) }
            assertEquals(1, calls)
            assertEquals("127.0.0.1", engine.requestHistory.single().url.host)
        }
    }

    @Test
    fun responseModelSubstitutionIsRejected() = runTest {
        val engine = MockEngine { respond(success().replace("fixture-vision", "other-model")) }
        Fixture(engine).use { fixture ->
            assertEquals("malformed_provider_response", assertFailsWith<UniversalAiException> {
                fixture.connector.respond(request())
            }.error.code.rawValue)
        }
    }

    private fun image() = UniversalAiContentPart.Image("image/png", png)
    private fun request(parts: List<UniversalAiContentPart> = listOf(image())) = UniversalAiContentRequest(
        target, listOf(UniversalAiContentInput(UniversalAiInputRole.User, parts)),
        generation = UniversalAiGenerationParameters(maxOutputTokens = 64),
    )
    private fun success() = """{"id":"fixture-response","object":"chat.completion","model":"fixture-vision","choices":[{"index":0,"message":{"role":"assistant","content":"red"},"finish_reason":"stop"}],"usage":{"prompt_tokens":10,"completion_tokens":1,"total_tokens":11}}"""

    private inner class Fixture(val engine: MockEngine) : AutoCloseable {
        var credentials = 0
        var modelEvidence = UniversalAiCapabilitySupportState.SUPPORTED
        private val transport = createKtorTransport(engine, followRedirects = false)
        private val adapter = OpenAiCompatibleChatCompletionsAdapter(
            UniversalAiProviderConfiguration(target.providerId, "http://127.0.0.1:11434/v1") {
                credentials++; "local-placeholder"
            }, transport,
        )
        val connector = UniversalAiConnector(adapter) { selected, operation, readiness ->
            UniversalAiMediaCapabilityEvidence(
                if (selected == target) modelEvidence else UniversalAiCapabilitySupportState.UNKNOWN,
                if (operation == UniversalAiMediaOperation.IMAGE_INPUT) UniversalAiCapabilitySupportState.SUPPORTED
                else UniversalAiCapabilitySupportState.UNSUPPORTED,
                readiness,
            )
        }
        override fun close() { connector.close(); transport.close(); engine.close() }
    }
}
