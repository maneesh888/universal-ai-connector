package com.myadidi.universalai.connector.internal.provider.openaicompatible

import com.myadidi.universalai.connector.UniversalAiProviderConfiguration
import com.myadidi.universalai.connector.contract.UniversalAiContentPart
import com.myadidi.universalai.connector.contract.UniversalAiContentRequest
import com.myadidi.universalai.connector.contract.unsupportedMediaException
import com.myadidi.universalai.connector.contract.ModelId
import com.myadidi.universalai.connector.contract.OutputId
import com.myadidi.universalai.connector.contract.RequestId
import com.myadidi.universalai.connector.contract.ResponseId
import com.myadidi.universalai.connector.contract.UniversalAiCompletionReason
import com.myadidi.universalai.connector.contract.UniversalAiError
import com.myadidi.universalai.connector.contract.UniversalAiErrorCategory
import com.myadidi.universalai.connector.contract.UniversalAiErrorCode
import com.myadidi.universalai.connector.contract.UniversalAiException
import com.myadidi.universalai.connector.contract.UniversalAiInputRole
import com.myadidi.universalai.connector.contract.UniversalAiModelDescriptor
import com.myadidi.universalai.connector.contract.UniversalAiOutput
import com.myadidi.universalai.connector.contract.UniversalAiRequest
import com.myadidi.universalai.connector.contract.UniversalAiResponse
import com.myadidi.universalai.connector.contract.UniversalAiResponseFormat
import com.myadidi.universalai.connector.contract.UniversalAiResponseFormatKind
import com.myadidi.universalai.connector.contract.UniversalAiStreamEvent
import com.myadidi.universalai.connector.contract.UniversalAiTarget
import com.myadidi.universalai.connector.contract.UniversalAiUsage
import com.myadidi.universalai.connector.contract.extension.ExtensionValue
import com.myadidi.universalai.connector.internal.ConnectorEngine
import com.myadidi.universalai.connector.internal.provider.OPENAI_COMPATIBLE_PROVIDER_ID
import com.myadidi.universalai.connector.internal.provider.OPENAI_COMPATIBLE_PROVIDER_CAPABILITY_PROFILE
import com.myadidi.universalai.connector.internal.provider.OPENAI_COMPATIBLE_UNKNOWN_MODEL_CAPABILITIES
import com.myadidi.universalai.connector.internal.provider.ProviderModelDiscovery
import com.myadidi.universalai.connector.internal.provider.ProviderModelListResult
import com.myadidi.universalai.connector.internal.provider.chatcompletions.ChatCompletionsStreamSignal
import com.myadidi.universalai.connector.internal.provider.chatcompletions.ChatCompletionsStreamTranslator
import com.myadidi.universalai.connector.internal.provider.chatcompletions.hasChatCompletionsEventStreamContentType
import com.myadidi.universalai.connector.internal.provider.openai.OpenAiStructuredOutput
import com.myadidi.universalai.connector.internal.transport.ConnectorResponseMetadata
import com.myadidi.universalai.connector.internal.transport.ConnectorServerSentEventReader
import com.myadidi.universalai.connector.internal.transport.ConnectorTransport
import com.myadidi.universalai.connector.internal.transport.ConnectorTransportChunkReader
import com.myadidi.universalai.connector.internal.transport.ConnectorTransportHeader
import com.myadidi.universalai.connector.internal.transport.ConnectorTransportRequest
import com.myadidi.universalai.connector.internal.transport.ConnectorTransportResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.transform
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement

internal class OpenAiCompatibleChatCompletionsAdapter(
    private val configuration: UniversalAiProviderConfiguration,
    private val transport: ConnectorTransport,
) : ConnectorEngine, ProviderModelDiscovery {
    override suspend fun listModels(): ProviderModelListResult {
        val credential = resolveCredential()
        val request =
            ConnectorTransportRequest(
                method = "GET",
                baseUrl = configuration.validatedBaseUrl,
                endpoint = MODELS_ENDPOINT,
                adapterHeaders =
                    listOf(
                        ConnectorTransportHeader(
                            name = "authorization",
                            value = "Bearer $credential",
                        ),
                        ConnectorTransportHeader(
                            name = "accept",
                            value = JSON_CONTENT_TYPE,
                        ),
                    ),
            )
        return transport.execute(request) { response ->
            when {
                response.statusCode in 200..299 ->
                    ProviderModelListResult.Supported(translateModelList(response))
                response.statusCode in UNSUPPORTED_DISCOVERY_STATUS_CODES ->
                    ProviderModelListResult.Unsupported
                else -> throw providerFailure(response)
            }
        }
    }

    override suspend fun respond(request: UniversalAiRequest): UniversalAiResponse {
        validateRequest(request)
        val transportRequest = transportRequest(request, stream = false)
        return transport.execute(transportRequest) { response ->
            if (response.statusCode !in 200..299) {
                throw providerFailure(response)
            }
            translateSuccessfulResponse(request.target, request.responseFormat, response)
        }
    }

    /**
     * P10 image experiment only. Normal client registrations still advertise unsupported media;
     * this seam is reachable only through the internal proof harness with independent evidence.
     * It does not enable image support for arbitrary OpenAI-compatible endpoints or models.
     */
    override suspend fun respond(request: UniversalAiContentRequest): UniversalAiResponse {
        val wire = request.toExperimentalImageWire()
        val transportRequest = transportRequest(
            OPENAI_COMPATIBLE_WIRE_JSON.encodeToString(wire).encodeToByteArray(),
            stream = false,
        )
        return transport.execute(transportRequest) { response ->
            if (response.statusCode !in 200..299) throw providerFailure(response)
            translateSuccessfulResponse(request.target, request.responseFormat, response)
        }
    }

    override fun stream(request: UniversalAiRequest): Flow<UniversalAiStreamEvent> =
        channelFlow<ChatCompletionsStreamSignal> {
            try {
                validateRequest(request)
                val transportRequest = transportRequest(request, stream = true)
                transport.execute(transportRequest) { response ->
                    if (response.statusCode !in 200..299) {
                        throw providerFailure(response)
                    }
                    if (!response.hasChatCompletionsEventStreamContentType()) {
                        throw malformedOpenAiCompatibleStream()
                    }
                    val reader = ConnectorServerSentEventReader(response.body)
                    val translator =
                        ChatCompletionsStreamTranslator(
                            request = request,
                            providerId = OPENAI_COMPATIBLE_PROVIDER_ID,
                            metadata = response.metadata,
                            json = OPENAI_COMPATIBLE_WIRE_JSON,
                            malformedStream = ::malformedOpenAiCompatibleStream,
                            providerError = ::openAiCompatibleStreamProviderFailure,
                        )
                    while (true) {
                        val event = reader.readEvent() ?: break
                        translator.translate(event).forEach { translated ->
                            send(ChatCompletionsStreamSignal.Event(translated))
                        }
                        if (translator.isTerminal) {
                            return@execute
                        }
                    }
                    translator.finish()
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Throwable) {
                send(ChatCompletionsStreamSignal.Failure(failure))
            }
        }
            .buffer(Channel.RENDEZVOUS)
            .transform { signal ->
                when (signal) {
                    is ChatCompletionsStreamSignal.Event -> emit(signal.event)
                    is ChatCompletionsStreamSignal.Failure -> throw signal.failure
                }
            }

    private fun transportRequest(
        request: UniversalAiRequest,
        stream: Boolean,
    ): ConnectorTransportRequest = transportRequest(
        OPENAI_COMPATIBLE_WIRE_JSON.encodeToString(request.toOpenAiCompatibleWire(stream)).encodeToByteArray(),
        stream,
    )

    private fun transportRequest(body: ByteArray, stream: Boolean): ConnectorTransportRequest {
        val credential = resolveCredential()
        return ConnectorTransportRequest(
            method = "POST",
            baseUrl = configuration.validatedBaseUrl,
            endpoint = CHAT_COMPLETIONS_ENDPOINT,
            adapterHeaders =
                listOf(
                    ConnectorTransportHeader(
                        name = "authorization",
                        value = "Bearer $credential",
                    ),
                    ConnectorTransportHeader(
                        name = "content-type",
                        value = JSON_CONTENT_TYPE,
                    ),
                    ConnectorTransportHeader(
                        name = "accept",
                        value = if (stream) EVENT_STREAM_CONTENT_TYPE else JSON_CONTENT_TYPE,
                    ),
                ),
            body = body,
        )
    }

    private fun validateRequest(request: UniversalAiRequest) {
        if (request.target.providerId != OPENAI_COMPATIBLE_PROVIDER_ID) {
            throw unsupportedRequest(OPENAI_COMPATIBLE_TARGET_MESSAGE)
        }
        when (request.responseFormat.kind) {
            UniversalAiResponseFormatKind.PlainText -> Unit
            UniversalAiResponseFormatKind.JsonSchema -> {
                val schema =
                    request.responseFormat.schema
                        ?: throw unsupportedRequest(OPENAI_COMPATIBLE_RESPONSE_FORMAT_MESSAGE)
                if (!OpenAiStructuredOutput.isSupported(schema)) {
                    throw unsupportedRequest(OPENAI_COMPATIBLE_STRUCTURED_SCHEMA_MESSAGE)
                }
            }

            else -> throw unsupportedRequest(OPENAI_COMPATIBLE_RESPONSE_FORMAT_MESSAGE)
        }
        if (!request.extensions.isEmpty) {
            throw unsupportedRequest(OPENAI_COMPATIBLE_EXTENSIONS_MESSAGE)
        }
        if (
            request.input.any { input ->
                input.role != UniversalAiInputRole.System &&
                    input.role != UniversalAiInputRole.User &&
                    input.role != UniversalAiInputRole.Assistant
            }
        ) {
            throw unsupportedRequest(OPENAI_COMPATIBLE_INPUT_ROLE_MESSAGE)
        }
    }

    private fun resolveCredential(): String {
        val credential =
            try {
                configuration.credentialSupplier()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                throw credentialFailure()
            }
        if (
            credential.isBlank() ||
            credential.length > MAX_CREDENTIAL_CHARACTERS ||
            credential.any { character ->
                character.isWhitespace() ||
                    character.code <= 0x1f ||
                    character.code == 0x7f
            }
        ) {
            throw credentialFailure()
        }
        return credential
    }

    private suspend fun translateSuccessfulResponse(
        target: UniversalAiTarget,
        responseFormat: UniversalAiResponseFormat,
        response: ConnectorTransportResponse,
    ): UniversalAiResponse {
        val bytes = readBoundedBody(response.body)
        val wire =
            try {
                val document =
                    OPENAI_COMPATIBLE_WIRE_JSON.parseToJsonElement(
                        bytes.decodeToString(throwOnInvalidSequence = true),
                    )
                if (
                    document !is JsonObject ||
                    ("usage" in document && document["usage"] == JsonNull)
                ) {
                    throw SerializationException("Malformed OpenAI-compatible response.")
                }
                OPENAI_COMPATIBLE_WIRE_JSON
                    .decodeFromJsonElement<OpenAiCompatibleChatCompletionResponseWire>(document)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: SerializationException) {
                throw malformedResponse()
            } catch (_: IllegalArgumentException) {
                throw malformedResponse()
            } catch (_: Throwable) {
                throw malformedResponse()
            }

        return try {
            wire.toCanonical(target, responseFormat, response.metadata)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: UniversalAiException) {
            throw failure
        } catch (_: Throwable) {
            throw malformedResponse()
        }
    }

    private suspend fun translateModelList(
        response: ConnectorTransportResponse,
    ): List<UniversalAiModelDescriptor> {
        val bytes = readBoundedBody(response.body)
        return try {
            val document =
                requireWireValue(
                    OPENAI_COMPATIBLE_WIRE_JSON.parseToJsonElement(
                        bytes.decodeToString(throwOnInvalidSequence = true),
                    ) as? JsonObject,
                )
            requireWire(document["object"] != JsonNull)
            val modelDocuments = requireWireValue(document["data"] as? JsonArray)
            requireWire(
                modelDocuments.all { modelDocument ->
                    modelDocument is JsonObject && modelDocument["object"] != JsonNull
                },
            )
            val wire =
                OPENAI_COMPATIBLE_WIRE_JSON.decodeFromJsonElement<OpenAiCompatibleModelListWire>(
                    document,
                )
            requireWire(wire.objectType == null || wire.objectType == "list")
            val wireModels = requireWireValue(wire.data)
            requireWire(wireModels.size <= MAX_DISCOVERED_MODELS)
            wireModels
                .map { model ->
                    requireWire(model.objectType == null || model.objectType == "model")
                    val target =
                        UniversalAiTarget(
                            providerId = OPENAI_COMPATIBLE_PROVIDER_ID,
                            modelId = ModelId.of(requireWireValue(model.id)),
                        )
                    UniversalAiModelDescriptor(
                        target = target,
                        capabilities =
                            com.myadidi.universalai.connector.contract.UniversalAiCapabilitySet.resolve(
                                providerProfile = OPENAI_COMPATIBLE_PROVIDER_CAPABILITY_PROFILE,
                                modelTarget = target,
                                modelOverrides = OPENAI_COMPATIBLE_UNKNOWN_MODEL_CAPABILITIES,
                            ),
                    )
                }.distinctBy { descriptor -> descriptor.target.modelId }
                .sortedBy { descriptor -> descriptor.target.modelId.rawValue }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: UniversalAiException) {
            throw failure
        } catch (_: Throwable) {
            throw malformedResponse()
        }
    }
}

/** Restricted non-streaming, plain-text-answer image experiment; never drops unsupported parts. */
private fun UniversalAiContentRequest.toExperimentalImageWire(): OpenAiCompatibleChatCompletionRequestWire {
    if (target.providerId != OPENAI_COMPATIBLE_PROVIDER_ID ||
        responseFormat != UniversalAiResponseFormat.PlainText || !extensions.isEmpty ||
        input.any { it.role != UniversalAiInputRole.System && it.role != UniversalAiInputRole.User &&
            it.role != UniversalAiInputRole.Assistant }) throw unsupportedMediaException()
    val messages = input.map { item ->
        OpenAiCompatibleMessageWire(item.role.rawValue, JsonArray(item.content.map { part ->
            when (part) {
                is UniversalAiContentPart.Text -> JsonObject(mapOf(
                    "type" to JsonPrimitive("text"), "text" to JsonPrimitive(part.text),
                ))
                is UniversalAiContentPart.Image -> {
                    // Signature checks reject obvious MIME spoofing, not all malformed images.
                    // Full decoding, preprocessing and trusted dimensions remain host-owned.
                    val bytes = part.bytes
                    val validSignature = when (part.mimeType) {
                        "image/png" -> bytes.size >= 8 && bytes.take(8) ==
                            listOf(137, 80, 78, 71, 13, 10, 26, 10).map { it.toByte() }
                        "image/jpeg" -> bytes.size >= 3 && bytes[0] == 0xff.toByte() &&
                            bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte()
                        else -> false
                    }
                    if (!validSignature) throw unsupportedMediaException()
                    JsonObject(mapOf(
                        "type" to JsonPrimitive("image_url"),
                        "image_url" to JsonObject(mapOf(
                            "url" to JsonPrimitive("data:${part.mimeType};base64,${part.encodedBytes()}"),
                        )),
                    ))
                }
                is UniversalAiContentPart.Audio -> throw unsupportedMediaException()
            }
        }))
    }
    return OpenAiCompatibleChatCompletionRequestWire(
        model = target.modelId.rawValue,
        messages = messages,
        maxTokens = generation.maxOutputTokens,
        temperature = generation.temperature,
        topP = generation.topP,
        stop = generation.stopSequences.takeIf { it.isNotEmpty() },
    )
}

private fun UniversalAiRequest.toOpenAiCompatibleWire(
    stream: Boolean,
):
    OpenAiCompatibleChatCompletionRequestWire =
    OpenAiCompatibleChatCompletionRequestWire(
        model = target.modelId.rawValue,
        messages =
            input.map { item ->
                OpenAiCompatibleMessageWire(
                    role = item.role.rawValue,
                    content = JsonPrimitive(item.content),
                )
            },
        stream = stream,
        streamOptions = OpenAiCompatibleStreamOptionsWire(includeUsage = true).takeIf { stream },
        maxTokens = generation.maxOutputTokens,
        temperature = generation.temperature,
        topP = generation.topP,
        stop = generation.stopSequences.takeIf { values -> values.isNotEmpty() },
        responseFormat = responseFormat.toOpenAiCompatibleWireOrNull(),
    )

private fun UniversalAiResponseFormat.toOpenAiCompatibleWireOrNull():
    OpenAiCompatibleResponseFormatWire? =
    schema?.let { schema ->
        OpenAiCompatibleResponseFormatWire(
            type = "json_schema",
            jsonSchema =
                OpenAiCompatibleJsonSchemaWire(
                    name = OPENAI_COMPATIBLE_STRUCTURED_OUTPUT_NAME,
                    strict = true,
                    schema = schema.elementForSerialization(),
                ),
        )
    }

internal fun OpenAiCompatibleChatCompletionResponseWire.toCanonical(
    request: UniversalAiRequest,
    metadata: ConnectorResponseMetadata,
): UniversalAiResponse = toCanonical(request.target, request.responseFormat, metadata)

private fun OpenAiCompatibleChatCompletionResponseWire.toCanonical(
    target: UniversalAiTarget,
    responseFormat: UniversalAiResponseFormat,
    metadata: ConnectorResponseMetadata,
): UniversalAiResponse {
    if (error != null) {
        throw providerResponseFailure(metadata)
    }
    requireWire(objectType == "chat.completion")
    val responseId = ResponseId.of(requireWireValue(id))
    val responseModel = ModelId.of(requireWireValue(model))
    requireWire(responseModel == target.modelId)
    val choice = requireWireValue(choices).singleOrNull() ?: throw malformedResponse()
    if (choice.error != null) {
        throw providerResponseFailure(metadata)
    }
    requireWire(choice.delta == null)
    requireWire(choice.index == 0)
    val message = requireWireValue(choice.message)
    requireWire(message.role == "assistant")
    requireWire(
        message.refusal == null &&
            message.annotations == null &&
            message.images == null &&
            message.audio == null &&
            message.toolCalls == null &&
            message.functionCall == null,
    )
    val text = requireWireValue(message.content)
    requireWire(text.isNotBlank())

    return UniversalAiResponse(
        id = responseId,
        requestId = metadata.requestId.toCanonicalRequestIdOrNull(),
        target = target,
        outputs = listOf(text.toCanonicalOutput(responseFormat, responseId)),
        usage = usage?.toCanonical(),
        completionReason = requireWireValue(choice.finishReason).toCanonicalCompletionReason(),
    )
}

private fun String.toCanonicalOutput(
    responseFormat: UniversalAiResponseFormat,
    responseId: ResponseId,
): UniversalAiOutput =
    responseFormat.schema?.let { schema ->
        val value =
            OpenAiStructuredOutput.parseAndValidate(
                json = this,
                schema = schema,
            ) ?: throw malformedStructuredResponse()
        UniversalAiOutput.structuredJson(
            id = OutputId.of(responseId.rawValue),
            index = 0,
            value = value,
        )
    } ?: UniversalAiOutput.text(
        id = OutputId.of(responseId.rawValue),
        index = 0,
        text = this,
    )

private fun String.toCanonicalCompletionReason(): UniversalAiCompletionReason =
    when (this) {
        "stop" -> UniversalAiCompletionReason.Stop
        "length" -> UniversalAiCompletionReason.MaxOutputTokens
        "content_filter" -> UniversalAiCompletionReason.ContentFilter
        else -> throw malformedResponse()
    }

private fun OpenAiCompatibleUsageWire.toCanonical(): UniversalAiUsage {
    val input = requireWireValue(promptTokens)
    val output = requireWireValue(completionTokens)
    val total = requireWireValue(totalTokens)
    requireWire(input >= 0 && output >= 0 && total >= 0)
    val inputDetails =
        buildMap {
            promptDetails?.cachedTokens?.let { value ->
                requireWire(value >= 0)
                put("cached_tokens", value)
            }
        }
    val outputDetails =
        buildMap {
            completionDetails?.reasoningTokens?.let { value ->
                requireWire(value >= 0)
                put("reasoning_tokens", value)
            }
        }
    return UniversalAiUsage(
        inputTokens = input,
        outputTokens = output,
        totalTokens = total,
        inputDetails = inputDetails,
        outputDetails = outputDetails,
    )
}

private fun String?.toCanonicalRequestIdOrNull(): RequestId? =
    this?.let { value ->
        try {
            RequestId.of(value)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

private suspend fun readBoundedBody(reader: ConnectorTransportChunkReader): ByteArray {
    var buffer = ByteArray(INITIAL_RESPONSE_BODY_CAPACITY)
    var size = 0
    var chunkCount = 0
    while (true) {
        val chunk = reader.readChunk() ?: break
        chunkCount += 1
        if (
            chunkCount > MAX_RESPONSE_BODY_CHUNKS ||
            chunk.size > MAX_RESPONSE_BODY_BYTES - size
        ) {
            throw malformedResponse()
        }
        val requiredSize = size + chunk.size
        if (requiredSize > buffer.size) {
            var expandedSize = buffer.size
            while (expandedSize < requiredSize) {
                expandedSize = minOf(MAX_RESPONSE_BODY_BYTES, expandedSize * 2)
            }
            buffer = buffer.copyOf(expandedSize)
        }
        chunk.copyInto(buffer, destinationOffset = size)
        size = requiredSize
    }
    requireWire(size > 0)
    return if (size == buffer.size) buffer else buffer.copyOf(size)
}

private fun providerFailure(response: ConnectorTransportResponse): UniversalAiException =
    statusErrorMapping(response.statusCode).toException(
        metadata = response.metadata.safeErrorMetadata(response.statusCode),
    )

private fun providerResponseFailure(metadata: ConnectorResponseMetadata): UniversalAiException =
    PROVIDER_FAILURE_MAPPING.toException(
        metadata = metadata.safeErrorMetadata(SUCCESS_STATUS_CODE),
    )

private fun openAiCompatibleStreamProviderFailure(
    element: JsonElement,
    metadata: ConnectorResponseMetadata,
): UniversalAiException {
    if (element !is JsonObject || element.isEmpty()) {
        throw malformedOpenAiCompatibleStream()
    }
    return providerResponseFailure(metadata)
}

private fun statusErrorMapping(statusCode: Int): ProviderErrorMapping =
    when (statusCode) {
        400, 409, 413, 422 ->
            ProviderErrorMapping(
                category = UniversalAiErrorCategory.Validation,
                code = "provider_invalid_request",
                message = OPENAI_COMPATIBLE_INVALID_REQUEST_MESSAGE,
            )
        401 ->
            ProviderErrorMapping(
                category = UniversalAiErrorCategory.Authentication,
                code = "provider_authentication_failed",
                message = OPENAI_COMPATIBLE_AUTHENTICATION_MESSAGE,
            )
        402, 403 ->
            ProviderErrorMapping(
                category = UniversalAiErrorCategory.Authorization,
                code = "provider_permission_denied",
                message = OPENAI_COMPATIBLE_PERMISSION_MESSAGE,
            )
        404 ->
            ProviderErrorMapping(
                category = UniversalAiErrorCategory.NotFound,
                code = "provider_resource_not_found",
                message = OPENAI_COMPATIBLE_NOT_FOUND_MESSAGE,
            )
        408, 504 ->
            ProviderErrorMapping(
                category = UniversalAiErrorCategory.Provider,
                code = "provider_request_timeout",
                message = OPENAI_COMPATIBLE_TIMEOUT_MESSAGE,
            )
        429 ->
            ProviderErrorMapping(
                category = UniversalAiErrorCategory.RateLimit,
                code = "provider_rate_limited",
                message = OPENAI_COMPATIBLE_RATE_LIMIT_MESSAGE,
            )
        502, 503 ->
            ProviderErrorMapping(
                category = UniversalAiErrorCategory.Provider,
                code = "provider_unavailable",
                message = OPENAI_COMPATIBLE_UNAVAILABLE_MESSAGE,
            )
        in 500..599 ->
            ProviderErrorMapping(
                category = UniversalAiErrorCategory.Provider,
                code = "provider_server_error",
                message = OPENAI_COMPATIBLE_SERVER_ERROR_MESSAGE,
            )
        else -> PROVIDER_FAILURE_MAPPING
    }

private fun ConnectorResponseMetadata.safeErrorMetadata(
    statusCode: Int,
): ExtensionValue.ObjectValue {
    val members = linkedMapOf<String, ExtensionValue>()
    members["statusCode"] = ExtensionValue.number(statusCode.toString())
    requestId?.let { value -> members["requestId"] = ExtensionValue.string(value) }
    retryAfterMillis?.let { value ->
        members["retryAfterMillis"] = ExtensionValue.number(value.toString())
    }
    return ExtensionValue.objectValue(members)
}

private data class ProviderErrorMapping(
    val category: UniversalAiErrorCategory,
    val code: String,
    val message: String,
) {
    fun toException(metadata: ExtensionValue.ObjectValue): UniversalAiException =
        UniversalAiException(
            UniversalAiError(
                category = category,
                code = UniversalAiErrorCode.of(code),
                message = message,
                metadata = metadata,
            ),
        )
}

private fun credentialFailure(): UniversalAiException =
    UniversalAiException(
        UniversalAiError(
            category = UniversalAiErrorCategory.Authentication,
            code = UniversalAiErrorCode.of("missing_credential"),
            message = OPENAI_COMPATIBLE_CREDENTIAL_MESSAGE,
        ),
    )

private fun unsupportedRequest(message: String): UniversalAiException =
    UniversalAiException(
        UniversalAiError(
            category = UniversalAiErrorCategory.Validation,
            code = UniversalAiErrorCode.InvalidRequest,
            message = message,
        ),
    )

private fun malformedResponse(): UniversalAiException =
    UniversalAiException(
        UniversalAiError(
            category = UniversalAiErrorCategory.Protocol,
            code = UniversalAiErrorCode.of("malformed_provider_response"),
            message = OPENAI_COMPATIBLE_MALFORMED_RESPONSE_MESSAGE,
        ),
    )

private fun malformedStructuredResponse(): UniversalAiException =
    UniversalAiException(
        UniversalAiError(
            category = UniversalAiErrorCategory.Protocol,
            code = UniversalAiErrorCode.of("invalid_structured_provider_response"),
            message = OPENAI_COMPATIBLE_INVALID_STRUCTURED_RESPONSE_MESSAGE,
        ),
    )

internal fun malformedOpenAiCompatibleStream(): UniversalAiException =
    UniversalAiException(
        UniversalAiError(
            category = UniversalAiErrorCategory.Protocol,
            code = UniversalAiErrorCode.of("malformed_provider_stream"),
            message = OPENAI_COMPATIBLE_MALFORMED_STREAM_MESSAGE,
        ),
    )

private fun requireWire(condition: Boolean) {
    if (!condition) {
        throw malformedResponse()
    }
}

private fun <T : Any> requireWireValue(value: T?): T {
    requireWire(value != null)
    return checkNotNull(value)
}

internal const val OPENAI_COMPATIBLE_CREDENTIAL_MESSAGE: String =
    "The OpenAI-compatible endpoint requires a non-blank host-supplied credential."
internal const val OPENAI_COMPATIBLE_MALFORMED_RESPONSE_MESSAGE: String =
    "The OpenAI-compatible response was malformed or unsupported."
internal const val OPENAI_COMPATIBLE_TARGET_MESSAGE: String =
    "The generic adapter accepts only the canonical openai-compatible provider."
internal const val OPENAI_COMPATIBLE_RESPONSE_FORMAT_MESSAGE: String =
    "The generic adapter supports only plain-text and governed JSON-schema responses."
internal const val OPENAI_COMPATIBLE_STRUCTURED_SCHEMA_MESSAGE: String =
    "The requested schema cannot be represented faithfully by the generic adapter."
internal const val OPENAI_COMPATIBLE_INVALID_STRUCTURED_RESPONSE_MESSAGE: String =
    "The OpenAI-compatible structured response did not satisfy the requested schema."
internal const val OPENAI_COMPATIBLE_EXTENSIONS_MESSAGE: String =
    "The active generic adapter package does not support request extensions."
internal const val OPENAI_COMPATIBLE_INPUT_ROLE_MESSAGE: String =
    "The generic adapter supports only system, user, and assistant text input roles."
internal const val OPENAI_COMPATIBLE_MALFORMED_STREAM_MESSAGE: String =
    "The OpenAI-compatible response stream was malformed or unsupported."
internal const val OPENAI_COMPATIBLE_PROVIDER_FAILURE_MESSAGE: String =
    "The OpenAI-compatible endpoint could not complete the request."
internal const val OPENAI_COMPATIBLE_INVALID_REQUEST_MESSAGE: String =
    "The OpenAI-compatible endpoint rejected the request."
internal const val OPENAI_COMPATIBLE_AUTHENTICATION_MESSAGE: String =
    "The OpenAI-compatible endpoint rejected the request authentication."
internal const val OPENAI_COMPATIBLE_PERMISSION_MESSAGE: String =
    "The OpenAI-compatible endpoint denied access to the requested resource."
internal const val OPENAI_COMPATIBLE_NOT_FOUND_MESSAGE: String =
    "The OpenAI-compatible endpoint could not find the requested resource."
internal const val OPENAI_COMPATIBLE_RATE_LIMIT_MESSAGE: String =
    "The OpenAI-compatible endpoint rate-limited or quota-limited the request."
internal const val OPENAI_COMPATIBLE_TIMEOUT_MESSAGE: String =
    "The OpenAI-compatible endpoint timed out while processing the request."
internal const val OPENAI_COMPATIBLE_UNAVAILABLE_MESSAGE: String =
    "The OpenAI-compatible endpoint is temporarily unavailable."
internal const val OPENAI_COMPATIBLE_SERVER_ERROR_MESSAGE: String =
    "The OpenAI-compatible endpoint encountered a server error."

private const val CHAT_COMPLETIONS_ENDPOINT: String = "chat/completions"
private const val MODELS_ENDPOINT: String = "models"
private const val JSON_CONTENT_TYPE: String = "application/json"
private const val EVENT_STREAM_CONTENT_TYPE: String = "text/event-stream"
private const val MAX_CREDENTIAL_CHARACTERS: Int = 8_192
private const val MAX_RESPONSE_BODY_BYTES: Int = 8 * 1_024 * 1_024
private const val INITIAL_RESPONSE_BODY_CAPACITY: Int = 8 * 1_024
private const val MAX_RESPONSE_BODY_CHUNKS: Int = 4 * 1_024
private const val SUCCESS_STATUS_CODE: Int = 200
private const val MAX_DISCOVERED_MODELS: Int = 2_048
private const val OPENAI_COMPATIBLE_STRUCTURED_OUTPUT_NAME: String = "universal_ai_response"

private val PROVIDER_FAILURE_MAPPING =
    ProviderErrorMapping(
        category = UniversalAiErrorCategory.Provider,
        code = "provider_request_failed",
        message = OPENAI_COMPATIBLE_PROVIDER_FAILURE_MESSAGE,
    )

private val UNSUPPORTED_DISCOVERY_STATUS_CODES: Set<Int> = setOf(404, 405, 501)

internal val OPENAI_COMPATIBLE_WIRE_JSON =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = false
    }
