package com.myadidi.universalai.connector

import com.myadidi.universalai.connector.contract.ModelId
import com.myadidi.universalai.connector.contract.ProviderId
import com.myadidi.universalai.connector.contract.UniversalAiCapabilitySupportState
import com.myadidi.universalai.connector.contract.UniversalAiCompletionReason
import com.myadidi.universalai.connector.contract.UniversalAiContentInput
import com.myadidi.universalai.connector.contract.UniversalAiContentPart
import com.myadidi.universalai.connector.contract.UniversalAiContentRequest
import com.myadidi.universalai.connector.contract.UniversalAiGenerationParameters
import com.myadidi.universalai.connector.contract.UniversalAiInputRole
import com.myadidi.universalai.connector.contract.UniversalAiTarget
import com.myadidi.universalai.connector.internal.provider.openaicompatible.OpenAiCompatibleChatCompletionsAdapter
import com.myadidi.universalai.connector.internal.transport.ConnectorBaseUrl
import com.myadidi.universalai.connector.internal.transport.ConnectorTransport
import com.myadidi.universalai.connector.internal.transport.ConnectorTransportHeader
import com.myadidi.universalai.connector.internal.transport.ConnectorTransportRequest
import com.myadidi.universalai.connector.internal.transport.createKtorTransport
import io.ktor.client.engine.cio.CIO
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.test.Test

/**
 * Opt-in JVM behavior proof, not a public capability registration or release acceptance gate.
 * Uses only a pinned, already-installed local model and synthetic, in-memory PNGs. Ordinary tests
 * must exclude this class; the dedicated task must explicitly enable the system property below.
 * No model installation, migration, service reconfiguration, credentials or remote fallback.
 */
class LocalImagePocTest {
    @Test
    fun pinnedLocalModelAnswersFromThreeDifferentPreparedImages(): Unit {
        try {
            requirePoc(System.getProperty("uac.localImagePoc.enabled") == "true", "explicit_opt_in_required")
            runBlocking {
                withTimeout(OVERALL_TIMEOUT_MILLIS) {
                    runImageProof()
                }
            }
        } catch (failure: PocFailure) {
            // Never attach the provider/JSON/file-system exception as a cause or suppressed error.
            throw AssertionError("Local image POC: ${failure.safeCode}")
        } catch (_: Throwable) {
            throw AssertionError("Local image POC failed; request and response content was not retained.")
        }
    }

    private suspend fun runImageProof() {
        var runtimeVerified = false
        val provider = UniversalAiProviderConfiguration(
            providerId = TARGET.providerId,
            baseUrl = "$LOCAL_ORIGIN/v1",
            credentialSupplier = { "local-poc-placeholder" },
        )
        val configuration = UniversalAiConnectorConfiguration(
            providers = listOf(provider),
            connectTimeoutMillis = 5_000,
            requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS,
        )
        // The internal connector constructor owns no transport lease. This test closes both.
        val httpEngine = CIO.create()
        try {
            val transport = createKtorTransport(httpEngine, configuration.transportTimeouts, followRedirects = false)
            try {
                val connector = UniversalAiConnector(
                    engine = OpenAiCompatibleChatCompletionsAdapter(provider, transport),
                    mediaEvidence = { target, operation, readiness ->
                        UniversalAiMediaCapabilityEvidence(
                            modelEndpoint = if (runtimeVerified && target == TARGET) {
                                UniversalAiCapabilitySupportState.SUPPORTED
                            } else {
                                UniversalAiCapabilitySupportState.UNKNOWN
                            },
                            connector = if (operation == UniversalAiMediaOperation.IMAGE_INPUT) {
                                UniversalAiCapabilitySupportState.SUPPORTED
                            } else {
                                UniversalAiCapabilitySupportState.UNSUPPORTED
                            },
                            hostReadiness = readiness,
                        )
                    },
                )
                try {
                    requirePoc(
                        connector.mediaCapabilities(TARGET, UniversalAiMediaHostReadiness.READY).imageInput.state ==
                            UniversalAiMediaCapabilityState.UNKNOWN,
                        "unverified_runtime_must_be_unknown",
                    )
                    val fixtureColors = listOf("red" to Color.RED, "blue" to Color.BLUE, "green" to Color.GREEN)
                    for ((expectedColor, color) in fixtureColors) {
                        runtimeVerified = false
                        verifyLocalRuntimeAndDisk(transport)
                        runtimeVerified = true
                        val capabilities = connector.mediaCapabilities(TARGET, UniversalAiMediaHostReadiness.READY)
                        requirePoc(capabilities.imageInput.state == UniversalAiMediaCapabilityState.SUPPORTED, "image_capability_not_ready")
                        requirePoc(capabilities.audioInput.state == UniversalAiMediaCapabilityState.UNSUPPORTED, "audio_capability_must_remain_unsupported")
                        requirePoc(
                            connector.mediaCapabilities(
                                UniversalAiTarget(TARGET.providerId, ModelId.of("unverified-poc-model")),
                                UniversalAiMediaHostReadiness.READY,
                            ).imageInput.state == UniversalAiMediaCapabilityState.UNKNOWN,
                            "unverified_model_must_be_unknown",
                        )

                        val bytes = syntheticPng(color)
                        val checksum = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
                            "%02x".format(it.toInt() and 0xff)
                        }
                        val request = UniversalAiContentRequest(
                            target = TARGET,
                            input = listOf(UniversalAiContentInput(
                                role = UniversalAiInputRole.User,
                                content = listOf(
                                    UniversalAiContentPart.Image("image/png", bytes, IMAGE_SIZE, IMAGE_SIZE),
                                    UniversalAiContentPart.Text("What color is the large square? Reply with only the color name."),
                                ),
                            )),
                            generation = UniversalAiGenerationParameters(maxOutputTokens = 512, temperature = 0.0),
                        )
                        val started = System.nanoTime()
                        val response = withTimeout(REQUEST_TIMEOUT_MILLIS) { connector.respond(request) }
                        val elapsedMillis = (System.nanoTime() - started) / 1_000_000
                        requirePoc(response.target == TARGET, "response_target_mismatch")
                        requirePoc(response.completionReason == UniversalAiCompletionReason.Stop, "response_did_not_stop_normally")
                        requirePoc(response.outputs.size == 1, "unexpected_output_count")
                        val answer = response.outputs.single().text?.lowercase().orEmpty()
                        val containsExpected = Regex("\\b$expectedColor\\b").containsMatchIn(answer)
                        val containsAlternative = fixtureColors.any { (alternative, _) ->
                            alternative != expectedColor && Regex("\\b$alternative\\b").containsMatchIn(answer)
                        }
                        requirePoc(containsExpected && !containsAlternative, "image_color_assertion_failed")
                        val usage = response.usage ?: throw PocFailure("usage_missing")
                        requirePoc(usage.totalTokens > 0 && usage.outputTokens > 0, "usage_invalid")
                        // Deliberately omit model values, paths, prompts, image content and raw output.
                        println(
                            "LOCAL_IMAGE_POC sha256=$checksum bytes=${bytes.size} latency_ms=$elapsedMillis " +
                                "input_tokens=${usage.inputTokens} output_tokens=${usage.outputTokens} " +
                                "total_tokens=${usage.totalTokens} success=true",
                        )
                    }
                    runtimeVerified = false
                    verifyLocalRuntimeAndDisk(transport)
                    println("LOCAL_IMAGE_POC all_fixtures_passed=true")
                } finally {
                    runtimeVerified = false
                    connector.close()
                }
            } finally {
                transport.close()
            }
        } finally {
            httpEngine.close()
        }
    }

    private suspend fun verifyLocalRuntimeAndDisk(transport: ConnectorTransport) {
        val version = localJson(transport, "/api/version")
        requirePoc(version.string("version") == EXPECTED_RUNTIME, "runtime_version_mismatch")
        val tags = localJson(transport, "/api/tags")["models"] as? JsonArray ?: throw PocFailure("model_inventory_missing")
        val selected = tags.filterIsInstance<JsonObject>().singleOrNull { it.string("name") == MODEL }
            ?: throw PocFailure("pinned_model_missing")
        requirePoc(selected.string("digest") == EXPECTED_MODEL_DIGEST, "model_digest_mismatch")
        requirePoc(selected["remote_host"] == null && selected["remote_model"] == null, "remote_model_forbidden")
        val modelBytes = (selected["size"] as? JsonPrimitive)?.longOrNull ?: throw PocFailure("model_size_missing")
        requirePoc(modelBytes == EXPECTED_MODEL_BYTES, "model_size_mismatch")
        val show = localJson(transport, "/api/show", "{\"model\":\"$MODEL\"}")
        val capabilities = show["capabilities"] as? JsonArray ?: throw PocFailure("model_capabilities_missing")
        requirePoc(capabilities.any { (it as? JsonPrimitive)?.content == "vision" }, "vision_evidence_missing")

        // The server supplies the actual blob path, so a custom storage volume is not guessed from
        // this JVM's environment. Only file metadata is read; paths and Modelfile text stay private.
        val fromLine = show.string("modelfile")?.lineSequence()?.firstOrNull { it.startsWith("FROM ") }
            ?: throw PocFailure("model_storage_unknown")
        val blobPath = Path.of(fromLine.removePrefix("FROM ").trim().removeSurrounding("\""))
        requirePoc(blobPath.isAbsolute && Files.isRegularFile(blobPath), "model_storage_unavailable")
        val actualBlob = blobPath.toRealPath()
        requirePoc(actualBlob.parent.fileName.toString() == "blobs", "model_storage_unverified")
        val freeBytes = Files.getFileStore(actualBlob).usableSpace
        // In pinned v0.40.11, server/routes.go scheduleRunnerForModel leaves the compatibility
        // migration call disabled. No whole-model conversion is requested by this proof. Keep
        // scratch/swap headroom, and re-review this assumption before changing the runtime pin.
        requirePoc(freeBytes >= DISK_RESERVE_BYTES, "model_volume_disk_readiness_blocked")
    }

    private suspend fun localJson(
        transport: ConnectorTransport,
        path: String,
        body: String? = null,
    ): JsonObject {
        requirePoc(path in setOf("/api/version", "/api/tags", "/api/show"), "unexpected_preflight_route")
        val request = ConnectorTransportRequest(
            method = if (body == null) "GET" else "POST",
            baseUrl = LOCAL_BASE_URL,
            endpoint = path.removePrefix("/"),
            adapterHeaders = buildList {
                add(ConnectorTransportHeader("accept", "application/json"))
                if (body != null) add(ConnectorTransportHeader("content-type", "application/json"))
            },
            body = body?.encodeToByteArray(),
        )
        // Reuse the no-redirect transport so cancellation covers connection, headers and body.
        return withTimeout(PREFLIGHT_TIMEOUT_MILLIS) {
            transport.execute(request) { response ->
                requirePoc(response.statusCode == 200, "preflight_http_failed")
                val bytes = ByteArrayOutputStream()
                while (true) {
                    val chunk = response.body.readChunk() ?: break
                    requirePoc(chunk.size <= MAX_PREFLIGHT_BYTES - bytes.size(), "preflight_body_too_large")
                    bytes.write(chunk)
                }
                Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
                    ?: throw PocFailure("preflight_json_invalid")
            }
        }
    }

    private fun syntheticPng(color: Color): ByteArray {
        val image = BufferedImage(IMAGE_SIZE, IMAGE_SIZE, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = Color.WHITE
            graphics.fillRect(0, 0, IMAGE_SIZE, IMAGE_SIZE)
            graphics.color = color
            graphics.fillRect(32, 32, 192, 192)
        } finally {
            graphics.dispose()
        }
        val bytes = ByteArrayOutputStream()
        MemoryCacheImageOutputStream(bytes).use { output ->
            requirePoc(ImageIO.write(image, "png", output), "png_encoder_unavailable")
        }
        image.flush()
        return bytes.toByteArray()
    }

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.content

    private fun requirePoc(condition: Boolean, code: String) {
        if (!condition) throw PocFailure(code)
    }

    private class PocFailure(val safeCode: String) : RuntimeException()

    private companion object {
        const val LOCAL_ORIGIN = "http://127.0.0.1:11434"
        const val MODEL = "gemma4:e2b"
        const val EXPECTED_RUNTIME = "0.40.11"
        const val EXPECTED_MODEL_DIGEST = "7fbdbf8f5e45a75bb122155ed546e765b4d9c53a1285f62fd9f506baa1c5a47e"
        const val EXPECTED_MODEL_BYTES = 7_162_405_886L
        const val DISK_RESERVE_BYTES = 2L * 1_024 * 1_024 * 1_024
        const val REQUEST_TIMEOUT_MILLIS = 180_000L
        const val OVERALL_TIMEOUT_MILLIS = 600_000L
        const val PREFLIGHT_TIMEOUT_MILLIS = 15_000L
        const val MAX_PREFLIGHT_BYTES = 1_048_576
        const val IMAGE_SIZE = 256
        val LOCAL_BASE_URL = ConnectorBaseUrl.parse(LOCAL_ORIGIN)
        val TARGET = UniversalAiTarget(ProviderId.of("openai-compatible"), ModelId.of(MODEL))
    }
}
