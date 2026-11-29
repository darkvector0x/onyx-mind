package com.onyxmind.app.data.inference

import com.onyxmind.app.domain.inference.AvailableModelFileResolver
import com.onyxmind.app.domain.inference.GenerationEvent
import com.onyxmind.app.domain.inference.GenerationRequest
import com.onyxmind.app.domain.inference.ModelRuntime
import com.onyxmind.app.domain.inference.ModelRuntimeError
import com.onyxmind.app.domain.inference.ModelRuntimeResult
import com.onyxmind.app.domain.inference.ModelRuntimeState
import com.onyxmind.app.domain.inference.ModelRuntimeStatus
import com.onyxmind.app.domain.inference.NativeGenerationStep
import com.onyxmind.app.domain.inference.NativeModelRuntime
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.resources.RamPreflight
import com.onyxmind.app.domain.resources.RamPreflightStatus
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ModelRuntimeManager(
    private val modelRepository: ModelRepository,
    private val modelFileResolver: AvailableModelFileResolver,
    private val ramPreflight: RamPreflight,
    private val nativeRuntime: NativeModelRuntime,
    private val nativeDispatcher: CoroutineDispatcher,
    private val stopDispatcher: CoroutineDispatcher,
) : ModelRuntime {
    private class ActiveGeneration(
        val id: Long,
        val modelHandle: Long,
        val modelId: String,
        val ramPreflightStatus: RamPreflightStatus?,
    ) {
        val stopRequested = AtomicBoolean(false)
        val stopFailure = AtomicReference<ModelRuntimeError?>()
        val done = CompletableDeferred<Unit>()
    }

    private val operationMutex = Mutex()
    private val mutableState = MutableStateFlow(ModelRuntimeState())

    // These properties are confined to operationMutex and are never exposed to the UI.
    private var nativeHandle: Long? = null
    private var nativeModelId: String? = null
    private var nextGenerationId = 1L

    @Volatile
    private var activeGeneration: ActiveGeneration? = null

    override val state: StateFlow<ModelRuntimeState> = mutableState.asStateFlow()

    override suspend fun load(modelId: String?): ModelRuntimeResult {
        stopActiveGenerationAndAwait()
        return operationMutex.withLock {
            currentCoroutineContext().ensureActive()
            try {
                loadLocked(modelId)
            } catch (cancellation: CancellationException) {
                if (nativeHandle == null) {
                    mutableState.value = ModelRuntimeState()
                }
                throw cancellation
            }
        }
    }

    override fun generate(request: GenerationRequest): Flow<GenerationEvent> = flow {
        var generation: ActiveGeneration? = null
        var rejectedError: ModelRuntimeError? = null
        var generationId = 0L
        operationMutex.withLock {
            currentCoroutineContext().ensureActive()
            generationId = allocateGenerationId()
            val handle = nativeHandle
            when {
                mutableState.value.status == ModelRuntimeStatus.Generating -> {
                    rejectedError = ModelRuntimeError.GenerationInProgress
                }
                handle == null || mutableState.value.status != ModelRuntimeStatus.Ready -> {
                    rejectedError = ModelRuntimeError.ModelNotReady
                }
                else -> {
                    generation = ActiveGeneration(
                        id = generationId,
                        modelHandle = handle,
                        modelId = nativeModelId ?: mutableState.value.modelId.orEmpty(),
                        ramPreflightStatus = mutableState.value.ramPreflightStatus,
                    )
                    activeGeneration = generation
                    mutableState.value = mutableState.value.copy(
                        status = ModelRuntimeStatus.Generating,
                        error = null,
                    )
                }
            }
        }

        val active = generation
        if (active == null) {
            emit(
                GenerationEvent.Failed(
                    generationId = generationId,
                    error = rejectedError ?: ModelRuntimeError.ModelNotReady,
                    partialResponse = "",
                ),
            )
            return@flow
        }

        emit(GenerationEvent.Started(active.id))
        val decoder = Utf8StreamingDecoder()
        val response = StringBuilder()
        var terminalEventReached = false
        try {
            val removedMessages = startNativeGeneration(active, request)
            if (removedMessages > 0) {
                emit(GenerationEvent.HistoryTruncated(active.id, removedMessages))
            }

            while (true) {
                active.stopFailure.get()?.let { error ->
                    terminalEventReached = true
                    fail(error, active.modelId, active.ramPreflightStatus)
                    emit(GenerationEvent.Failed(active.id, error, response.toString()))
                    return@flow
                }
                if (active.stopRequested.get()) {
                    terminalEventReached = true
                    decoder.finish(stopped = true)
                    mutableState.value = readyState(active)
                    emit(GenerationEvent.Stopped(active.id, response.toString()))
                    return@flow
                }

                val step = nextNativeGeneration(active)
                // A native call can finish after stopGeneration(). Its result belongs to
                // the stopped generation and must not leak into this or a later response.
                if (active.stopRequested.get()) {
                    terminalEventReached = true
                    decoder.finish(stopped = true)
                    mutableState.value = readyState(active)
                    emit(GenerationEvent.Stopped(active.id, response.toString()))
                    return@flow
                }

                when (step.status) {
                    NativeGenerationStep.TEXT -> {
                        val decoded = decoder.append(step.bytes)
                        if (decoded.text.isNotEmpty()) {
                            response.append(decoded.text)
                            emit(GenerationEvent.Text(active.id, decoded.text))
                        }
                        if (decoded.isError) {
                            terminalEventReached = true
                            fail(
                                ModelRuntimeError.InvalidUtf8,
                                active.modelId,
                                active.ramPreflightStatus,
                            )
                            emit(
                                GenerationEvent.Failed(
                                    active.id,
                                    ModelRuntimeError.InvalidUtf8,
                                    response.toString(),
                                ),
                            )
                            return@flow
                        }
                    }
                    NativeGenerationStep.COMPLETED -> {
                        val decoded = decoder.finish(stopped = false)
                        if (decoded.text.isNotEmpty()) {
                            response.append(decoded.text)
                            emit(GenerationEvent.Text(active.id, decoded.text))
                        }
                        terminalEventReached = true
                        if (decoded.isError) {
                            fail(
                                ModelRuntimeError.InvalidUtf8,
                                active.modelId,
                                active.ramPreflightStatus,
                            )
                            emit(
                                GenerationEvent.Failed(
                                    active.id,
                                    ModelRuntimeError.InvalidUtf8,
                                    response.toString(),
                                ),
                            )
                        } else {
                            mutableState.value = readyState(active)
                            emit(GenerationEvent.Completed(active.id, response.toString()))
                        }
                        return@flow
                    }
                    NativeGenerationStep.STOPPED -> {
                        val decoded = decoder.finish(stopped = true)
                        terminalEventReached = true
                        if (decoded.isError) {
                            fail(
                                ModelRuntimeError.InvalidUtf8,
                                active.modelId,
                                active.ramPreflightStatus,
                            )
                            emit(
                                GenerationEvent.Failed(
                                    active.id,
                                    ModelRuntimeError.InvalidUtf8,
                                    response.toString(),
                                ),
                            )
                        } else {
                            mutableState.value = readyState(active)
                            emit(GenerationEvent.Stopped(active.id, response.toString()))
                        }
                        return@flow
                    }
                    else -> {
                        terminalEventReached = true
                        fail(
                            ModelRuntimeError.GenerationFailed,
                            active.modelId,
                            active.ramPreflightStatus,
                        )
                        emit(
                            GenerationEvent.Failed(
                                active.id,
                                ModelRuntimeError.GenerationFailed,
                                response.toString(),
                            ),
                        )
                        return@flow
                    }
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: NativeModelException) {
            terminalEventReached = true
            val runtimeError = error.toRuntimeError()
            fail(runtimeError, active.modelId, active.ramPreflightStatus)
            emit(GenerationEvent.Failed(active.id, runtimeError, response.toString()))
        } catch (_: RuntimeException) {
            terminalEventReached = true
            fail(
                ModelRuntimeError.NativeUnknownError,
                active.modelId,
                active.ramPreflightStatus,
            )
            emit(
                GenerationEvent.Failed(
                    active.id,
                    ModelRuntimeError.NativeUnknownError,
                    response.toString(),
                ),
            )
        } finally {
            if (!terminalEventReached) {
                requestNativeStop(active)
            }
            val cleaned = finishNativeGeneration(active)
            if (!cleaned) {
                fail(
                    ModelRuntimeError.GenerationCleanupFailed,
                    active.modelId,
                    active.ramPreflightStatus,
                )
            } else if (mutableState.value.status == ModelRuntimeStatus.Generating) {
                mutableState.value = readyState(active)
            }
            if (activeGeneration === active) {
                activeGeneration = null
            }
            active.done.complete(Unit)
        }
    }

    override suspend fun stopGeneration() {
        val active = activeGeneration ?: return
        requestNativeStop(active)
    }

    override suspend fun unload(): ModelRuntimeResult {
        stopActiveGenerationAndAwait()
        return operationMutex.withLock {
            currentCoroutineContext().ensureActive()
            if (mutableState.value.status == ModelRuntimeStatus.Generating) {
                return@withLock ModelRuntimeResult.Failure(ModelRuntimeError.GenerationInProgress)
            }

            val previousModelId = nativeModelId
            if (nativeHandle == null) {
                mutableState.value = ModelRuntimeState()
                return@withLock ModelRuntimeResult.Unloaded(previousModelId)
            }

            mutableState.value = mutableState.value.copy(
                status = ModelRuntimeStatus.Unloading,
                modelId = previousModelId,
                error = null,
            )
            val released = releaseNativeSession()
            if (!released) {
                val failure = fail(
                    error = ModelRuntimeError.UnloadFailed,
                    modelId = previousModelId,
                    ramPreflightStatus = mutableState.value.ramPreflightStatus,
                )
                currentCoroutineContext().ensureActive()
                return@withLock failure
            }

            mutableState.value = ModelRuntimeState()
            currentCoroutineContext().ensureActive()
            ModelRuntimeResult.Unloaded(previousModelId)
        }
    }

    private suspend fun loadLocked(requestedModelId: String?): ModelRuntimeResult {
        if (mutableState.value.status == ModelRuntimeStatus.Generating) {
            return ModelRuntimeResult.Failure(ModelRuntimeError.GenerationInProgress)
        }

        val targetModelId = requestedModelId ?: modelRepository.state.value.activeModelId
        if (targetModelId == null) {
            return if (nativeHandle == null) {
                fail(ModelRuntimeError.NoModelSelected, modelId = null)
            } else {
                ModelRuntimeResult.Failure(ModelRuntimeError.NoModelSelected)
            }
        }

        if (
            nativeHandle != null &&
            nativeModelId == targetModelId &&
            mutableState.value.status == ModelRuntimeStatus.Ready
        ) {
            return ModelRuntimeResult.Ready(targetModelId, reused = true)
        }

        if (nativeHandle != null) {
            val previousModelId = nativeModelId
            mutableState.value = ModelRuntimeState(
                status = ModelRuntimeStatus.Unloading,
                modelId = previousModelId,
            )
            if (!releaseNativeSession()) {
                val failure = fail(ModelRuntimeError.UnloadFailed, previousModelId)
                currentCoroutineContext().ensureActive()
                return failure
            }
            mutableState.value = ModelRuntimeState()
            currentCoroutineContext().ensureActive()
        }

        val modelFile = try {
            withContext(nativeDispatcher) {
                modelFileResolver.resolve(targetModelId)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: RuntimeException) {
            null
        }
        if (modelFile == null) {
            return fail(ModelRuntimeError.ModelUnavailable, targetModelId)
        }

        mutableState.value = ModelRuntimeState(
            status = ModelRuntimeStatus.CheckingResources,
            modelId = targetModelId,
        )
        val preflight = try {
            ramPreflight.check(targetModelId)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: RuntimeException) {
            return fail(ModelRuntimeError.PreflightFailed, targetModelId)
        }
        if (preflight.status != RamPreflightStatus.Unverified) {
            return fail(
                error = preflight.status.toRuntimeError(),
                modelId = targetModelId,
                ramPreflightStatus = preflight.status,
            )
        }

        mutableState.value = ModelRuntimeState(
            status = ModelRuntimeStatus.Loading,
            modelId = targetModelId,
            ramPreflightStatus = preflight.status,
        )
        val loadedHandle = loadNativeModel(modelFile.absolutePath, targetModelId)
        if (loadedHandle == null) {
            return ModelRuntimeResult.Failure(
                mutableState.value.error ?: ModelRuntimeError.NativeUnknownError,
            )
        }

        if (loadedHandle <= 0L) {
            return fail(
                ModelRuntimeError.NativeLoadFailed,
                targetModelId,
                preflight.status,
            )
        }

        // Record ownership immediately so cancellation cleanup can never lose a valid handle.
        nativeHandle = loadedHandle
        nativeModelId = targetModelId
        if (!currentCoroutineContext().isActive) {
            val released = releaseNativeSession()
            if (released) {
                mutableState.value = ModelRuntimeState()
            } else {
                fail(
                    ModelRuntimeError.UnloadFailed,
                    targetModelId,
                    preflight.status,
                )
            }
            currentCoroutineContext().ensureActive()
        }

        mutableState.value = ModelRuntimeState(
            status = ModelRuntimeStatus.Ready,
            modelId = targetModelId,
            ramPreflightStatus = preflight.status,
        )
        return ModelRuntimeResult.Ready(targetModelId, reused = false)
    }

    private suspend fun startNativeGeneration(
        active: ActiveGeneration,
        request: GenerationRequest,
    ): Int {
        val nativeResult = AtomicInteger(Int.MIN_VALUE)
        return withContext(NonCancellable + nativeDispatcher) {
            nativeRuntime.startGeneration(active.modelHandle, active.id, request)
                .also(nativeResult::set)
        }
    }

    private suspend fun nextNativeGeneration(active: ActiveGeneration): NativeGenerationStep {
        // Preserve the worker result until cancellation cleanup has finished. It is never
        // emitted after cancellation and the native session is always finished below.
        val nativeResult = AtomicReference<NativeGenerationStep>()
        return try {
            withContext(NonCancellable + nativeDispatcher) {
                nativeRuntime.nextGeneration(active.modelHandle, active.id).also(nativeResult::set)
            }
        } catch (cancellation: CancellationException) {
            nativeResult.set(null)
            throw cancellation
        }
    }

    private suspend fun requestNativeStop(active: ActiveGeneration) {
        if (!active.stopRequested.compareAndSet(false, true)) return
        val nativeResult = AtomicReference<Boolean>()
        try {
            val accepted = withContext(NonCancellable + stopDispatcher) {
                nativeRuntime.stopGeneration(active.modelHandle, active.id).also(nativeResult::set)
            }
            if (!accepted) {
                active.stopFailure.compareAndSet(null, ModelRuntimeError.GenerationNotFound)
            }
        } catch (_: CancellationException) {
            if (nativeResult.get() == false) {
                active.stopFailure.compareAndSet(null, ModelRuntimeError.GenerationNotFound)
            }
        } catch (error: NativeModelException) {
            active.stopFailure.compareAndSet(null, error.toRuntimeError())
        } catch (_: RuntimeException) {
            active.stopFailure.compareAndSet(null, ModelRuntimeError.NativeUnknownError)
        }
    }

    private suspend fun stopActiveGenerationAndAwait() {
        val active = activeGeneration ?: return
        requestNativeStop(active)
        active.done.await()
    }

    private suspend fun finishNativeGeneration(active: ActiveGeneration): Boolean {
        val nativeResult = AtomicReference<Boolean>()
        return try {
            withContext(NonCancellable + nativeDispatcher) {
                nativeRuntime.finishGeneration(active.modelHandle, active.id)
                    .also(nativeResult::set)
            }
        } catch (_: CancellationException) {
            nativeResult.get() ?: false
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun allocateGenerationId(): Long {
        check(nextGenerationId > 0L) { "Generation ID space exhausted" }
        return nextGenerationId++
    }

    private fun readyState(active: ActiveGeneration) = ModelRuntimeState(
        status = ModelRuntimeStatus.Ready,
        modelId = active.modelId,
        ramPreflightStatus = active.ramPreflightStatus,
    )

    private suspend fun loadNativeModel(path: String, modelId: String): Long? {
        // withContext can discard its return value when the caller is cancelled. Record the
        // handle on the worker first so the cancellation path can still release it.
        val nativeResult = AtomicLong(Long.MIN_VALUE)
        return try {
            withContext(NonCancellable + nativeDispatcher) {
                nativeRuntime.loadModel(path).also(nativeResult::set)
            }
        } catch (cancellation: CancellationException) {
            val loadedHandle = nativeResult.get()
            if (loadedHandle > 0L) {
                nativeHandle = loadedHandle
                nativeModelId = modelId
                val released = releaseNativeSession()
                if (released) {
                    mutableState.value = ModelRuntimeState()
                } else {
                    fail(
                        ModelRuntimeError.UnloadFailed,
                        modelId,
                        mutableState.value.ramPreflightStatus,
                    )
                }
            } else {
                mutableState.value = ModelRuntimeState()
            }
            throw cancellation
        } catch (error: NativeModelException) {
            if (!currentCoroutineContext().isActive) {
                mutableState.value = ModelRuntimeState()
                currentCoroutineContext().ensureActive()
            }
            fail(
                error = error.toRuntimeError(),
                modelId = mutableState.value.modelId,
                ramPreflightStatus = mutableState.value.ramPreflightStatus,
            )
            null
        } catch (_: RuntimeException) {
            if (!currentCoroutineContext().isActive) {
                mutableState.value = ModelRuntimeState()
                currentCoroutineContext().ensureActive()
            }
            fail(
                error = ModelRuntimeError.NativeUnknownError,
                modelId = mutableState.value.modelId,
                ramPreflightStatus = mutableState.value.ramPreflightStatus,
            )
            null
        }
    }

    private suspend fun releaseNativeSession(): Boolean {
        val handle = nativeHandle ?: return true
        val nativeResult = AtomicReference<Boolean>()
        return try {
            withContext(NonCancellable + nativeDispatcher) {
                val released = nativeRuntime.unloadModel(handle)
                nativeResult.set(released)
                if (released) {
                    nativeHandle = null
                    nativeModelId = null
                }
                released
            }
        } catch (_: CancellationException) {
            // The non-cancellable worker has completed. Preserve its recorded result and let
            // the caller propagate cancellation after publishing a truthful runtime state.
            nativeResult.get() ?: false
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun fail(
        error: ModelRuntimeError,
        modelId: String?,
        ramPreflightStatus: RamPreflightStatus? = null,
    ): ModelRuntimeResult.Failure {
        mutableState.value = ModelRuntimeState(
            status = ModelRuntimeStatus.Error,
            modelId = modelId,
            error = error,
            ramPreflightStatus = ramPreflightStatus,
        )
        return ModelRuntimeResult.Failure(error)
    }

    private fun RamPreflightStatus.toRuntimeError(): ModelRuntimeError = when (this) {
        RamPreflightStatus.MeasurementUnavailable -> ModelRuntimeError.MeasurementUnavailable
        RamPreflightStatus.NoModelSelected -> ModelRuntimeError.NoModelSelected
        RamPreflightStatus.ModelUnavailable -> ModelRuntimeError.ModelUnavailable
        RamPreflightStatus.LowMemory -> ModelRuntimeError.LowMemory
        RamPreflightStatus.BelowModelFileSize -> ModelRuntimeError.InsufficientRam
        RamPreflightStatus.Unverified -> ModelRuntimeError.PreflightFailed
    }

    private fun NativeModelException.toRuntimeError(): ModelRuntimeError = when (code) {
        NativeModelException.NATIVE_LIBRARY_UNAVAILABLE -> ModelRuntimeError.NativeLibraryUnavailable
        NativeModelException.INVALID_ARGUMENT -> ModelRuntimeError.NativeInvalidArgument
        NativeModelException.LOAD_FAILED -> ModelRuntimeError.NativeLoadFailed
        NativeModelException.ALLOCATION_FAILED -> ModelRuntimeError.NativeAllocationFailed
        NativeModelException.GENERATION_IN_PROGRESS -> ModelRuntimeError.GenerationInProgress
        NativeModelException.GENERATION_NOT_FOUND -> ModelRuntimeError.GenerationNotFound
        NativeModelException.CHAT_TEMPLATE_UNAVAILABLE -> ModelRuntimeError.ChatTemplateUnavailable
        NativeModelException.CONTEXT_OVERFLOW -> ModelRuntimeError.ContextOverflow
        NativeModelException.TOKENIZATION_FAILED -> ModelRuntimeError.TokenizationFailed
        NativeModelException.GENERATION_FAILED -> ModelRuntimeError.GenerationFailed
        else -> ModelRuntimeError.NativeUnknownError
    }
}
