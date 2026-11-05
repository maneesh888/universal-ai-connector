package com.myadidi.universalai.apple

import com.myadidi.universalai.connector.contract.UniversalAiContentRequest
import com.myadidi.universalai.connector.contract.UniversalAiRequest
import com.myadidi.universalai.connector.contract.contractRequire
import com.myadidi.universalai.connector.contract.json.CanonicalJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/** Private façade codec result. On success all document fields are present; otherwise only error. */
class AppleBridgeContentCodecResult(
    val json: String?,
    val metadata: AppleBridgeRequest?,
    val input: AppleBridgeJsonArray?,
    val error: AppleBridgeError?,
)

/**
 * Private Swift-package codec. Reuses the bounded common request parser and exact JSON values.
 * No connector, HTTP client, SDK media object, callback scope or long-lived buffer is created.
 */
class AppleContentContractCodec {
    fun encode(metadata: AppleBridgeRequest, input: AppleBridgeJsonArray): AppleBridgeContentCodecResult =
        safely {
            contractRequire(
                metadata.contractVersion == "1" && metadata.input.size == 1 &&
                    metadata.input.single().role == "user" && metadata.input.single().content == "_",
                "invalid_content_metadata",
                "",
            ) { "The private content metadata carrier is invalid." }
            BridgeContentBudget().check(input)
            val canonicalMetadata = metadata.toCanonicalRequest()
            val document = CanonicalJson.format
                .encodeToJsonElement(UniversalAiRequest.serializer(), canonicalMetadata)
                .jsonObject.toMutableMap()
            document["contractVersion"] = JsonPrimitive("2")
            document["input"] = input.toJsonElement()
            UniversalAiContentRequest.fromJson(JsonObject(document).toString())
        }

    fun decode(json: String): AppleBridgeContentCodecResult = safely {
        UniversalAiContentRequest.fromJson(json)
    }

    private fun safely(operation: () -> UniversalAiContentRequest): AppleBridgeContentCodecResult =
        try {
            val request = operation()
            val encoded = request.toJson()
            val document = CanonicalJson.parseToElement(encoded).jsonObject
            AppleBridgeContentCodecResult(
                json = encoded,
                metadata = request.metadataCarrier(),
                input = document.getValue("input").toAppleBridgeJsonValue() as AppleBridgeJsonArray,
                error = null,
            )
        } catch (failure: Throwable) {
            AppleBridgeContentCodecResult(null, null, null, failure.toAppleBridgeError())
        }
}

private fun UniversalAiContentRequest.metadataCarrier(): AppleBridgeRequest = AppleBridgeRequest(
    contractVersion = "1",
    target = AppleBridgeTarget(target.providerId.rawValue, target.modelId.rawValue),
    input = listOf(AppleBridgeTextInput("user", "_")),
    responseFormat = AppleBridgeResponseFormat(
        kind = responseFormat.kind.rawValue,
        schema = responseFormat.schema?.elementForSerialization()?.toAppleBridgeJsonValue(),
    ),
    generation = AppleBridgeGenerationParameters(
        hasMaxOutputTokens = generation.maxOutputTokens != null,
        maxOutputTokens = generation.maxOutputTokens?.toLong() ?: 0L,
        hasTemperature = generation.temperature != null,
        temperature = generation.temperature ?: 0.0,
        hasTopP = generation.topP != null,
        topP = generation.topP ?: 0.0,
        stopSequences = generation.stopSequences,
    ),
    extensions = extensions.toAppleBridgeExtensions(),
)

/** Guard the private tree before recursively materializing a second JSON representation. */
private class BridgeContentBudget {
    private var nodes = 0
    private var stringBytes = 0L

    fun check(value: AppleBridgeJsonValue, depth: Int = 0) {
        nodes += 1
        bounded(nodes <= 100_000 && depth <= 64)
        when (value) {
            is AppleBridgeJsonString -> count(value.value)
            is AppleBridgeJsonNumber -> count(value.rawValue)
            is AppleBridgeJsonArray -> {
                bounded(value.values.size <= 100_000 - nodes)
                value.values.forEach { check(it, depth + 1) }
            }
            is AppleBridgeJsonObject -> {
                bounded(value.entries.size <= 100_000 - nodes)
                value.entries.forEach {
                    count(it.name)
                    check(it.value, depth + 1)
                }
            }
            is AppleBridgeJsonBoolean, is AppleBridgeJsonNull -> Unit
        }
    }

    private fun count(value: String) {
        bounded(value.length <= 1_048_576)
        stringBytes += value.encodeToByteArray().size
        bounded(stringBytes <= 1_048_576)
    }

    private fun bounded(condition: Boolean) = contractRequire(condition, "content_document_limit_exceeded", "") {
        "The private content document exceeds the supported bound."
    }
}

/** Private data-only capability bridge; no model probing, credential lookup or endpoint exposure. */
class AppleBridgeMediaCapabilityEvidence(
    val modelEndpoint: String,
    val connector: String,
    val hostReadiness: String,
    val state: String,
)

class AppleMediaCapabilityResolver {
    @Throws(Exception::class)
    fun evidence(target: AppleBridgeTarget, operation: String, hostReadiness: String): AppleBridgeMediaCapabilityEvidence {
        val selected = com.myadidi.universalai.connector.contract.UniversalAiTarget(
            com.myadidi.universalai.connector.contract.ProviderId.of(target.providerRawValue),
            com.myadidi.universalai.connector.contract.ModelId.of(target.modelRawValue),
        )
        val result = com.myadidi.universalai.connector.currentMediaCapabilityEvidence(
            selected,
            com.myadidi.universalai.connector.UniversalAiMediaOperation.valueOf(operation),
            com.myadidi.universalai.connector.UniversalAiMediaHostReadiness.valueOf(hostReadiness),
        )
        return AppleBridgeMediaCapabilityEvidence(result.modelEndpoint.name, result.connector.name,
            result.hostReadiness.name, result.state.name)
    }
}
