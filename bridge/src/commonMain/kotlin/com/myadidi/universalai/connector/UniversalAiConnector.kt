@file:OptIn(kotlin.experimental.ExperimentalObjCRefinement::class)

package com.myadidi.universalai.connector

import com.myadidi.universalai.connector.contract.ProviderId
import com.myadidi.universalai.connector.contract.UniversalAiContentPart
import com.myadidi.universalai.connector.contract.UniversalAiContentRequest
import com.myadidi.universalai.connector.contract.UniversalAiError
import com.myadidi.universalai.connector.contract.UniversalAiErrorCategory
import com.myadidi.universalai.connector.contract.UniversalAiErrorCode
import com.myadidi.universalai.connector.contract.UniversalAiException
import com.myadidi.universalai.connector.contract.UniversalAiRequest
import com.myadidi.universalai.connector.contract.UniversalAiResponse
import com.myadidi.universalai.connector.contract.UniversalAiStreamEvent
import com.myadidi.universalai.connector.contract.UniversalAiStreamSequenceValidator
import com.myadidi.universalai.connector.contract.UniversalAiTarget
import com.myadidi.universalai.connector.contract.toUniversalAiException
import com.myadidi.universalai.connector.internal.ConnectorEngine
import com.myadidi.universalai.connector.internal.ConnectorResourceLease
import com.myadidi.universalai.connector.internal.ConnectorResourceOwnership
import com.myadidi.universalai.connector.internal.DeterministicConnectorEngine
import com.myadidi.universalai.connector.internal.provider.ProviderRegistration
import com.myadidi.universalai.connector.internal.provider.ProviderRegistry
import com.myadidi.universalai.connector.internal.provider.ProviderRoutingConnectorEngine
import com.myadidi.universalai.connector.internal.provider.builtInProviderRegistration
import com.myadidi.universalai.connector.internal.transport.ConnectorTransport
import com.myadidi.universalai.connector.internal.transport.createDefaultKtorTransport
import com.myadidi.universalai.connector.internal.transport.createKtorTransport
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.supervisorScope
import kotlin.native.HiddenFromObjC

/**
 * Product-facing client for Kotlin/JVM and Android consumers.
 *
 * A client instance is reusable, thread-safe, and supports concurrent requests and streams. It
 * owns its default HTTP transport, so callers close it when finished. Suspending work and cold
 * flows remain bound to the caller; cancelling the caller cancels the active operation.
 */
@HiddenFromObjC
class UniversalAiConnector private constructor(
    private val engine: ConnectorEngine,
    private val transportLease: ConnectorResourceLease,
    private val mediaEvidence: (UniversalAiTarget, UniversalAiMediaOperation, UniversalAiMediaHostReadiness) -> UniversalAiMediaCapabilityEvidence = ::currentMediaCapabilityEvidence,
) : AutoCloseable {
    private val closeSignal: CompletableJob = Job()
    private val capabilityScope = Any()

    /** Creates a connector that owns its supported platform HTTP client and engine. */
    constructor() : this(defaultComponents())

    /**
     * Creates a connector with immutable host-owned provider configuration.
     *
     * The connector owns its platform HTTP transport. Credential suppliers are invoked once per
     * provider request and their returned values are not retained.
     */
    constructor(configuration: UniversalAiConnectorConfiguration) :
        this(defaultComponents(configuration))

    /**
     * Creates a connector around a caller-owned Ktor engine.
     *
     * The connector owns and closes only its dedicated client wrapper. The caller retains
     * ownership of [httpEngine] and may share it with other connectors.
     */
    constructor(httpEngine: HttpClientEngine) : this(injectedEngineComponents(httpEngine))

    /**
     * Creates a configured connector around a caller-owned Ktor engine.
     *
     * The connector owns and closes only its dedicated client wrapper. The caller retains
     * ownership of [httpEngine].
     */
    constructor(
        configuration: UniversalAiConnectorConfiguration,
        httpEngine: HttpClientEngine,
    ) : this(injectedEngineComponents(httpEngine, configuration))

    internal constructor(
        engine: ConnectorEngine,
        mediaEvidence: (UniversalAiTarget, UniversalAiMediaOperation, UniversalAiMediaHostReadiness) -> UniversalAiMediaCapabilityEvidence = ::currentMediaCapabilityEvidence,
    ) :
        this(
            engine = engine,
            transportLease = ConnectorResourceLease.none(),
            mediaEvidence = mediaEvidence,
        )

    private constructor(components: ConnectorComponents) :
        this(
            engine = components.engine,
            transportLease = components.transportLease,
        )

    /** The current library version. */
    val version: String
        get() = LIBRARY_VERSION

    /** Returns one deterministic response in the caller's coroutine context. */
    suspend fun respond(request: UniversalAiRequest): UniversalAiResponse =
        try {
            runWhileOpen {
                engine.respond(request)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            throw failure.toUniversalAiException()
        }

    /** Typed request-family 2. Media requires current evidence before any engine/credential dispatch. */
    suspend fun respond(request: UniversalAiContentRequest): UniversalAiResponse =
        try {
            runWhileOpen {
                val operations = contentOperations(request)
                checkMedia(request.target, operations)
                if (operations.isEmpty()) engine.respond(request.toTextRequest())
                else engine.respond(request)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            throw failure.toUniversalAiException()
        }

    /** Keeps only lowered text or a sanitized error in the cold flow, never rejected media. */
    fun stream(request: UniversalAiContentRequest): Flow<UniversalAiStreamEvent> {
        val target = request.target
        val operations = contentOperations(request)
        val prepared = runCatching { prepareContent(request) }
        return flow {
            ensureOpen()
            currentCoroutineContext().ensureActive()
            checkMedia(target, operations)
            emitAll(streamWhileOpen(engine.stream(prepared.getOrThrow())))
        }.catch { failure ->
            if (failure is CancellationException) throw failure
            throw failure.toUniversalAiException()
        }
    }

    /** No network or credential lookup. Refresh when the host's readiness or selection changes. */
    suspend fun mediaCapabilities(
        target: UniversalAiTarget,
        hostReadiness: UniversalAiMediaHostReadiness = UniversalAiMediaHostReadiness.UNKNOWN,
    ): UniversalAiMediaCapabilitySnapshot = runWhileOpen {
        UniversalAiMediaCapabilitySnapshot(target, hostReadiness, capabilityScope, mediaEvidence)
    }

    /** Data-only validity check; callers supply their latest selection and readiness. */
    fun isCurrent(
        snapshot: UniversalAiMediaCapabilitySnapshot,
        target: UniversalAiTarget,
        hostReadiness: UniversalAiMediaHostReadiness,
    ): Boolean {
        if (!closeSignal.isActive || snapshot.owner !== capabilityScope || snapshot.target != target ||
            snapshot.hostReadiness != hostReadiness) return false
        val current = UniversalAiMediaCapabilitySnapshot(target, hostReadiness, capabilityScope, mediaEvidence)
        return listOf(current.imageInput to snapshot.imageInput, current.audioInput to snapshot.audioInput,
            current.audioTranscription to snapshot.audioTranscription, current.audioUnderstanding to snapshot.audioUnderstanding)
            .all { (now, old) -> now.modelEndpoint == old.modelEndpoint && now.connector == old.connector &&
                now.hostReadiness == old.hostReadiness }
    }

    private fun contentOperations(request: UniversalAiContentRequest): List<UniversalAiMediaOperation> =
        request.input.flatMap { item -> item.content }.mapNotNull { part ->
            when (part) {
                is UniversalAiContentPart.Image -> UniversalAiMediaOperation.IMAGE_INPUT
                is UniversalAiContentPart.Audio -> UniversalAiMediaOperation.AUDIO_INPUT
                is UniversalAiContentPart.Text -> null
            }
        }.distinct()

    private fun checkMedia(target: UniversalAiTarget,
                           operations: List<UniversalAiMediaOperation>) {
        // Never trust a cached UI snapshot. Prepared constructors establish byte readiness.
        operations.forEach { operation ->
            mediaEvidence(target, operation, UniversalAiMediaHostReadiness.READY).requireDispatchable()
        }
    }

    private fun prepareContent(request: UniversalAiContentRequest): UniversalAiRequest {
        checkMedia(request.target, contentOperations(request))
        return request.toTextRequest()
    }

    /** Lists a bounded model snapshot for one configured provider. */
    suspend fun listModels(providerId: ProviderId): UniversalAiModelListResult =
        try {
            runWhileOpen {
                (engine as? ProviderRoutingConnectorEngine)?.listModels(providerId)
                    ?: UniversalAiModelListResult.Unsupported(providerId)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Throwable) {
            throw failure.toUniversalAiException()
        }

    /**
     * Returns a cold, ordered stream that runs in the collector's coroutine context.
     *
     * Cancelling collection immediately cancels the active stream. A successful stream delivers
     * exactly one terminal event; the first terminal is authoritative and suppresses late
     * upstream events or failures.
     */
    fun stream(request: UniversalAiRequest): Flow<UniversalAiStreamEvent> =
        flow {
            ensureOpen()
            emitAll(streamWhileOpen(engine.stream(request)))
        }
            .catch { failure ->
                if (failure is CancellationException) {
                    throw failure
                }
                throw failure.toUniversalAiException()
            }

    private fun streamWhileOpen(
        source: Flow<UniversalAiStreamEvent>,
    ): Flow<UniversalAiStreamEvent> =
        channelFlow<ConnectorStreamSignal> {
            ensureOpen()
            val operationJob = coroutineContext.job
            val validator = UniversalAiStreamSequenceValidator()
            val terminalArbiter: CompletableJob = Job()
            var terminalAccepted = false
            val closeHandle =
                closeSignal.invokeOnCompletion {
                    val cancellation = closedOperationCancellation()
                    if (terminalArbiter.completeExceptionally(cancellation)) {
                        operationJob.cancel(cancellation)
                    }
                }
            try {
                source
                    .onEach { event ->
                        if (!terminalAccepted) {
                            validator.accept(event)
                            if (event.terminal) {
                                operationJob.ensureActive()
                                if (!terminalArbiter.complete()) {
                                    throw closedOperationCancellation()
                                }
                                terminalAccepted = true
                            }
                            send(ConnectorStreamSignal.Event(event))
                        }
                    }
                    .takeWhile { !terminalAccepted }
                    .collect()
                validator.finish()
            } catch (failure: Throwable) {
                if (terminalAccepted) {
                    validator.finish()
                } else if (!operationJob.isActive) {
                    throw failure
                } else {
                    send(ConnectorStreamSignal.Failure(failure))
                }
            } finally {
                closeHandle.dispose()
            }
        }
            .buffer(Channel.RENDEZVOUS)
            .transform { signal ->
                when (signal) {
                    is ConnectorStreamSignal.Event -> emit(signal.event)
                    is ConnectorStreamSignal.Failure -> throw signal.failure
                }
            }

    /**
     * Cancels active work and releases connector-owned transport resources.
     *
     * Closing is thread-safe and idempotent. The library version remains readable afterward.
     */
    override fun close() {
        if (closeSignal.complete()) {
            transportLease.close()
        }
    }

    private suspend fun <T> runWhileOpen(block: suspend () -> T): T {
        ensureOpen()
        return supervisorScope {
            val operation =
                async(start = CoroutineStart.LAZY) {
                    block()
                }
            val closeHandle =
                closeSignal.invokeOnCompletion {
                    operation.cancel(closedOperationCancellation())
                }
            try {
                operation.start()
                operation.await()
            } finally {
                closeHandle.dispose()
            }
        }
    }

    private fun ensureOpen() {
        if (!closeSignal.isActive) {
            throw closedConnectorException()
        }
    }

    companion object {
        const val LIBRARY_VERSION: String = UNIVERSAL_AI_CONNECTOR_VERSION
        const val SIMULATED_ERROR_INPUT: String = "__force_error__"

        internal const val CLOSED_MESSAGE: String = "The Adidi Universal AI Connector is closed."

        internal fun createForTesting(
            engineFactory: () -> ConnectorEngine,
            transport: ConnectorTransport,
            ownership: ConnectorResourceOwnership,
            providerRegistrations: List<ProviderRegistration> = emptyList(),
        ): UniversalAiConnector =
            connectorComponents(
                transportFactory = { transport },
                transportOwnership = ownership,
                engineFactory = engineFactory,
                providerRegistrations = providerRegistrations,
            ).let(::UniversalAiConnector)

        private fun defaultComponents(
            configuration: UniversalAiConnectorConfiguration =
                UniversalAiConnectorConfiguration.Empty,
        ): ConnectorComponents =
            connectorComponents(
                transportFactory = {
                    createDefaultKtorTransport(configuration.transportTimeouts)
                },
                transportOwnership = ConnectorResourceOwnership.Owned,
                providerRegistrations =
                    configuration.providersForRegistration().map(::builtInProviderRegistration),
            )

        private fun injectedEngineComponents(
            httpEngine: HttpClientEngine,
            configuration: UniversalAiConnectorConfiguration =
                UniversalAiConnectorConfiguration.Empty,
        ): ConnectorComponents =
            connectorComponents(
                transportFactory = {
                    createKtorTransport(httpEngine, configuration.transportTimeouts)
                },
                transportOwnership = ConnectorResourceOwnership.Owned,
                providerRegistrations =
                    configuration.providersForRegistration().map(::builtInProviderRegistration),
            )

        private fun connectorComponents(
            transportFactory: () -> ConnectorTransport,
            transportOwnership: ConnectorResourceOwnership,
            engineFactory: () -> ConnectorEngine = ::DeterministicConnectorEngine,
            providerRegistrations: List<ProviderRegistration> = emptyList(),
        ): ConnectorComponents {
            val transport = transportFactory()
            val lease =
                ConnectorResourceLease.of(
                    transport = transport,
                    ownership = transportOwnership,
                )
            return try {
                ConnectorComponents(
                    engine =
                        ProviderRoutingConnectorEngine(
                            registry =
                                ProviderRegistry(
                                    registrations = providerRegistrations,
                                    transport = transport,
                                ),
                            deterministicEngine = engineFactory(),
                        ),
                    transportLease = lease,
                )
            } catch (failure: Throwable) {
                try {
                    lease.close()
                } catch (_: Throwable) {
                    // Preserve the construction failure while still attempting owned cleanup.
                }
                throw failure
            }
        }

        private fun closedConnectorException(): UniversalAiException =
            UniversalAiException(
                UniversalAiError(
                    category = UniversalAiErrorCategory.Validation,
                    code = UniversalAiErrorCode.InvalidRequest,
                    message = CLOSED_MESSAGE,
                ),
            )

        private fun closedOperationCancellation(): CancellationException =
            CancellationException(CLOSED_MESSAGE)
    }
}

private data class ConnectorComponents(
    val engine: ConnectorEngine,
    val transportLease: ConnectorResourceLease,
)

private sealed interface ConnectorStreamSignal {
    data class Event(
        val event: UniversalAiStreamEvent,
    ) : ConnectorStreamSignal

    data class Failure(
        val failure: Throwable,
    ) : ConnectorStreamSignal
}
