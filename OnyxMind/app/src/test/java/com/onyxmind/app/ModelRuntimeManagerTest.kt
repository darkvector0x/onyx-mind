package com.onyxmind.app

import com.onyxmind.app.data.inference.ModelRuntimeManager
import com.onyxmind.app.data.inference.NativeModelException
import com.onyxmind.app.domain.inference.AvailableModelFileResolver
import com.onyxmind.app.domain.inference.ChatMessage
import com.onyxmind.app.domain.inference.ChatRole
import com.onyxmind.app.domain.inference.GenerationEvent
import com.onyxmind.app.domain.inference.GenerationRequest
import com.onyxmind.app.domain.inference.ModelRuntimeError
import com.onyxmind.app.domain.inference.ModelRuntimeResult
import com.onyxmind.app.domain.inference.ModelRuntimeStatus
import com.onyxmind.app.domain.inference.NativeGenerationStep
import com.onyxmind.app.domain.inference.NativeModelRuntime
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.ModelRepositoryState
import com.onyxmind.app.domain.model.ModelSelectionResult
import com.onyxmind.app.domain.resources.RamPreflight
import com.onyxmind.app.domain.resources.RamPreflightResult
import com.onyxmind.app.domain.resources.RamPreflightStatus
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelRuntimeManagerTest {
    @Test
    fun readyModelIsReusedWithoutAnotherNativeLoad() = runTest {
        val fixture = fixture()

        val first = fixture.manager.load()
        val second = fixture.manager.load()

        assertEquals(ModelRuntimeResult.Ready(MODEL_A, reused = false), first)
        assertEquals(ModelRuntimeResult.Ready(MODEL_A, reused = true), second)
        assertEquals(listOf("load:$MODEL_A"), fixture.native.events)
        assertEquals(ModelRuntimeStatus.Ready, fixture.manager.state.value.status)
        assertEquals(RamPreflightStatus.Unverified, fixture.manager.state.value.ramPreflightStatus)
        assertEquals(setOf(1L), fixture.native.activeHandles)
    }

    @Test
    fun blockingPreflightStatusesNeverReachTheNativeLayer() = runTest {
        val cases = listOf(
            RamPreflightStatus.MeasurementUnavailable to ModelRuntimeError.MeasurementUnavailable,
            RamPreflightStatus.NoModelSelected to ModelRuntimeError.NoModelSelected,
            RamPreflightStatus.ModelUnavailable to ModelRuntimeError.ModelUnavailable,
            RamPreflightStatus.LowMemory to ModelRuntimeError.LowMemory,
            RamPreflightStatus.BelowModelFileSize to ModelRuntimeError.InsufficientRam,
        )

        for ((status, expectedError) in cases) {
            val fixture = fixture(preflightStatus = status)
            val result = fixture.manager.load(MODEL_A)

            assertEquals(ModelRuntimeResult.Failure(expectedError), result)
            assertEquals(ModelRuntimeStatus.Error, fixture.manager.state.value.status)
            assertEquals(status, fixture.manager.state.value.ramPreflightStatus)
            assertTrue(fixture.native.events.isEmpty())
        }
    }

    @Test
    fun nativeFailuresAreMappedWithoutAReadyStateOrHandleLeak() = runTest {
        val cases = listOf(
            NativeModelException.NATIVE_LIBRARY_UNAVAILABLE to ModelRuntimeError.NativeLibraryUnavailable,
            NativeModelException.INVALID_ARGUMENT to ModelRuntimeError.NativeInvalidArgument,
            NativeModelException.LOAD_FAILED to ModelRuntimeError.NativeLoadFailed,
            NativeModelException.ALLOCATION_FAILED to ModelRuntimeError.NativeAllocationFailed,
            NativeModelException.UNKNOWN_NATIVE_ERROR to ModelRuntimeError.NativeUnknownError,
            99 to ModelRuntimeError.NativeUnknownError,
        )

        for ((code, expectedError) in cases) {
            val fixture = fixture()
            fixture.native.onLoad = { throw NativeModelException(code, "Test failure") }

            val result = fixture.manager.load(MODEL_A)

            assertEquals(ModelRuntimeResult.Failure(expectedError), result)
            assertEquals(ModelRuntimeStatus.Error, fixture.manager.state.value.status)
            assertEquals(expectedError, fixture.manager.state.value.error)
            assertTrue(fixture.native.activeHandles.isEmpty())
        }
    }

    @Test
    fun modelSwitchUnloadsTheOldModelBeforeLoadingTheNewOne() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)

        val result = fixture.manager.load(MODEL_B)

        assertEquals(ModelRuntimeResult.Ready(MODEL_B, reused = false), result)
        assertEquals(
            listOf("load:$MODEL_A", "unload:1", "load:$MODEL_B"),
            fixture.native.events,
        )
        assertEquals(setOf(2L), fixture.native.activeHandles)
        assertEquals(MODEL_B, fixture.manager.state.value.modelId)
    }

    @Test
    fun unloadIsIdempotentAndClearsThePublicState() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)

        val first = fixture.manager.unload()
        val second = fixture.manager.unload()

        assertEquals(ModelRuntimeResult.Unloaded(MODEL_A), first)
        assertEquals(ModelRuntimeResult.Unloaded(null), second)
        assertEquals(listOf("load:$MODEL_A", "unload:1"), fixture.native.events)
        assertEquals(ModelRuntimeStatus.NotLoaded, fixture.manager.state.value.status)
        assertTrue(fixture.native.activeHandles.isEmpty())
    }

    @Test
    fun unavailableFileStopsBeforePreflightAndNativeLoad() = runTest {
        val fixture = fixture(availableModelIds = emptySet())

        val result = fixture.manager.load(MODEL_A)

        assertEquals(ModelRuntimeResult.Failure(ModelRuntimeError.ModelUnavailable), result)
        assertTrue(fixture.preflight.checkedModelIds.isEmpty())
        assertTrue(fixture.native.events.isEmpty())
    }

    @Test
    fun cancellationAfterNativeReturnUnloadsTheNewHandle() = runTest {
        val fixture = fixture()
        lateinit var loadJob: Job
        fixture.native.onLoad = {
            loadJob.cancel()
            77L
        }

        loadJob = launch { fixture.manager.load(MODEL_A) }
        advanceUntilIdle()

        assertTrue(loadJob.isCancelled)
        assertEquals(listOf("load:$MODEL_A", "unload:77"), fixture.native.events)
        assertTrue(fixture.native.activeHandles.isEmpty())
        assertEquals(ModelRuntimeStatus.NotLoaded, fixture.manager.state.value.status)
    }

    @Test
    fun failedCancellationCleanupKeepsTheHandleForAnExplicitRetry() = runTest {
        val fixture = fixture()
        lateinit var loadJob: Job
        fixture.native.onLoad = {
            loadJob.cancel()
            88L
        }
        fixture.native.onUnload = { false }

        loadJob = launch { fixture.manager.load(MODEL_A) }
        advanceUntilIdle()

        assertTrue(loadJob.isCancelled)
        assertEquals(setOf(88L), fixture.native.activeHandles)
        assertEquals(ModelRuntimeStatus.Error, fixture.manager.state.value.status)
        assertEquals(ModelRuntimeError.UnloadFailed, fixture.manager.state.value.error)

        fixture.native.onUnload = { true }
        val retry = fixture.manager.unload()

        assertEquals(ModelRuntimeResult.Unloaded(MODEL_A), retry)
        assertEquals(listOf("load:$MODEL_A", "unload:88", "unload:88"), fixture.native.events)
        assertTrue(fixture.native.activeHandles.isEmpty())
        assertEquals(ModelRuntimeStatus.NotLoaded, fixture.manager.state.value.status)
    }

    @Test
    fun cancellationDuringPreflightLeavesNoLoadingStateBehind() = runTest {
        val fixture = fixture()
        fixture.preflight.beforeResult = { awaitCancellation() }
        val loadJob = launch { fixture.manager.load(MODEL_A) }
        advanceUntilIdle()
        assertEquals(ModelRuntimeStatus.CheckingResources, fixture.manager.state.value.status)

        loadJob.cancel()
        advanceUntilIdle()

        assertTrue(loadJob.isCancelled)
        assertEquals(ModelRuntimeStatus.NotLoaded, fixture.manager.state.value.status)
        assertTrue(fixture.native.events.isEmpty())
    }

    @Test
    fun cancellationDuringUnloadCompletesNativeReleaseBeforePropagating() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)
        lateinit var unloadJob: Job
        fixture.native.onUnload = {
            unloadJob.cancel()
            true
        }

        unloadJob = launch { fixture.manager.unload() }
        advanceUntilIdle()

        assertTrue(unloadJob.isCancelled)
        assertTrue(fixture.native.activeHandles.isEmpty())
        assertEquals(ModelRuntimeStatus.NotLoaded, fixture.manager.state.value.status)
    }

    @Test
    fun preflightExceptionIsReportedWithoutCallingNativeLoad() = runTest {
        val fixture = fixture()
        fixture.preflight.beforeResult = { throw IllegalStateException("Measurement failed") }

        val result = fixture.manager.load(MODEL_A)

        assertEquals(ModelRuntimeResult.Failure(ModelRuntimeError.PreflightFailed), result)
        assertEquals(ModelRuntimeStatus.Error, fixture.manager.state.value.status)
        assertTrue(fixture.native.events.isEmpty())
    }

    @Test
    fun failedUnloadCanBeRetriedWithoutLosingOwnership() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)
        fixture.native.onUnload = { false }

        val failed = fixture.manager.unload()
        assertEquals(ModelRuntimeResult.Failure(ModelRuntimeError.UnloadFailed), failed)
        assertEquals(setOf(1L), fixture.native.activeHandles)
        assertEquals(ModelRuntimeStatus.Error, fixture.manager.state.value.status)

        fixture.native.onUnload = { true }
        val retry = fixture.manager.unload()
        assertEquals(ModelRuntimeResult.Unloaded(MODEL_A), retry)
        assertTrue(fixture.native.activeHandles.isEmpty())
    }

    @Test
    fun noActiveSelectionAndNonPositiveNativeHandleAreExplicitFailures() = runTest {
        val noSelection = fixture(activeModelId = null)
        assertEquals(
            ModelRuntimeResult.Failure(ModelRuntimeError.NoModelSelected),
            noSelection.manager.load(),
        )
        assertTrue(noSelection.native.events.isEmpty())

        val invalidHandle = fixture()
        invalidHandle.native.onLoad = { 0L }
        assertEquals(
            ModelRuntimeResult.Failure(ModelRuntimeError.NativeLoadFailed),
            invalidHandle.manager.load(MODEL_A),
        )
        assertTrue(invalidHandle.native.activeHandles.isEmpty())
        assertEquals(ModelRuntimeStatus.Error, invalidHandle.manager.state.value.status)
    }

    @Test
    fun successfulStreamingEmitsOrderedTextAndCompletedResponse() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)
        fixture.native.steps += listOf(
            textStep("Hel"),
            textStep("lo"),
            NativeGenerationStep(NativeGenerationStep.COMPLETED, ByteArray(0)),
        )

        val events = fixture.manager.generate(generationRequest()).toList()

        assertEquals(GenerationEvent.Started(1L), events[0])
        assertEquals(GenerationEvent.Text(1L, "Hel"), events[1])
        assertEquals(GenerationEvent.Text(1L, "lo"), events[2])
        assertEquals(GenerationEvent.Completed(1L, "Hello"), events[3])
        assertEquals(ModelRuntimeStatus.Ready, fixture.manager.state.value.status)
        assertEquals(listOf(1L), fixture.native.finishedGenerationIds)
        assertTrue(fixture.native.activeGenerationIds.isEmpty())
    }

    @Test
    fun utf8CharacterSplitAcrossNativeStepsIsEmittedOnlyOnceComplete() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)
        fixture.native.steps += listOf(
            NativeGenerationStep(NativeGenerationStep.TEXT, byteArrayOf(0xE2.toByte())),
            NativeGenerationStep(NativeGenerationStep.TEXT, byteArrayOf(0x82.toByte())),
            NativeGenerationStep(NativeGenerationStep.TEXT, byteArrayOf(0xAC.toByte())),
            NativeGenerationStep(NativeGenerationStep.COMPLETED, ByteArray(0)),
        )

        val events = fixture.manager.generate(generationRequest()).toList()

        assertEquals(GenerationEvent.Text(1L, "€"), events[1])
        assertEquals(GenerationEvent.Completed(1L, "€"), events.last())
        assertEquals(3, events.size)
    }

    @Test
    fun nativeStopAndFailureBothRetainThePartialResponse() = runTest {
        val stopped = fixture()
        stopped.manager.load(MODEL_A)
        stopped.native.steps += listOf(
            textStep("partial"),
            NativeGenerationStep(NativeGenerationStep.STOPPED, ByteArray(0)),
        )
        val stoppedEvents = stopped.manager.generate(generationRequest()).toList()
        assertEquals(GenerationEvent.Stopped(1L, "partial"), stoppedEvents.last())
        assertEquals(ModelRuntimeStatus.Ready, stopped.manager.state.value.status)

        val failed = fixture()
        failed.manager.load(MODEL_A)
        failed.native.steps += textStep("partial")
        failed.native.onNext = { _, _ ->
            if (failed.native.nextCalls == 1) {
                textStep("partial")
            } else {
                throw NativeModelException(NativeModelException.GENERATION_FAILED, "Decode failed")
            }
        }
        val failedEvents = failed.manager.generate(generationRequest()).toList()
        assertEquals(
            GenerationEvent.Failed(1L, ModelRuntimeError.GenerationFailed, "partial"),
            failedEvents.last(),
        )
        assertEquals(ModelRuntimeStatus.Error, failed.manager.state.value.status)
    }

    @Test
    fun templateAndContextFailuresAreMappedWithoutEmittingText() = runTest {
        val cases = listOf(
            NativeModelException.CHAT_TEMPLATE_UNAVAILABLE to ModelRuntimeError.ChatTemplateUnavailable,
            NativeModelException.CONTEXT_OVERFLOW to ModelRuntimeError.ContextOverflow,
            NativeModelException.TOKENIZATION_FAILED to ModelRuntimeError.TokenizationFailed,
        )
        for ((code, expected) in cases) {
            val fixture = fixture()
            fixture.manager.load(MODEL_A)
            fixture.native.onStart = { _, _, _ ->
                throw NativeModelException(code, "Invalid generation setup")
            }

            val events = fixture.manager.generate(generationRequest()).toList()

            assertEquals(GenerationEvent.Started(1L), events.first())
            assertEquals(GenerationEvent.Failed(1L, expected, ""), events.last())
            assertEquals(ModelRuntimeStatus.Error, fixture.manager.state.value.status)
            assertTrue(fixture.native.activeGenerationIds.isEmpty())
        }
    }

    @Test
    fun historyTruncationAndRequestParametersReachTheNativeBoundary() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)
        fixture.native.onStart = { _, _, _ -> 2 }
        val request = generationRequest(
            history = listOf(
                ChatMessage(ChatRole.User, "old question"),
                ChatMessage(ChatRole.Assistant, "old answer"),
                ChatMessage(ChatRole.User, "newer question"),
            ),
        )

        val events = fixture.manager.generate(request).toList()

        assertEquals(GenerationEvent.HistoryTruncated(1L, 2), events[1])
        assertEquals(GenerationEvent.Completed(1L, ""), events.last())
        assertEquals(listOf(request), fixture.native.requests)
    }

    @Test
    fun generationIdsIncreaseAndOldNativeStepsCannotEnterANewResponse() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)

        fixture.native.steps += listOf(
            textStep("first"),
            NativeGenerationStep(NativeGenerationStep.STOPPED, ByteArray(0)),
        )
        val first = fixture.manager.generate(generationRequest()).toList()
        fixture.native.steps += listOf(
            textStep("second"),
            NativeGenerationStep(NativeGenerationStep.COMPLETED, ByteArray(0)),
        )
        val second = fixture.manager.generate(generationRequest()).toList()

        assertEquals(GenerationEvent.Stopped(1L, "first"), first.last())
        assertEquals(GenerationEvent.Started(2L), second.first())
        assertEquals(GenerationEvent.Completed(2L, "second"), second.last())
        assertFalse(second.any { it is GenerationEvent.Text && it.text == "first" })
        assertEquals(listOf(1L, 2L), fixture.native.finishedGenerationIds)
    }

    @Test
    fun parallelGenerationIsRejectedWithoutDisturbingTheActiveSession() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)
        var nestedEvents: List<GenerationEvent>? = null
        fixture.native.onNext = { _, _ ->
            nestedEvents = runBlocking {
                fixture.manager.generate(generationRequest()).toList()
            }
            NativeGenerationStep(NativeGenerationStep.COMPLETED, ByteArray(0))
        }

        val outerEvents = fixture.manager.generate(generationRequest()).toList()

        assertEquals(GenerationEvent.Completed(1L, ""), outerEvents.last())
        assertEquals(
            listOf(GenerationEvent.Failed(2L, ModelRuntimeError.GenerationInProgress, "")),
            nestedEvents,
        )
        assertEquals(ModelRuntimeStatus.Ready, fixture.manager.state.value.status)
        assertEquals(1, fixture.native.startCalls)
    }

    @Test
    fun incompleteUtf8FailsAtNormalEndButIsDiscardedAtExplicitStop() = runTest {
        val failed = fixture()
        failed.manager.load(MODEL_A)
        failed.native.steps += listOf(
            NativeGenerationStep(NativeGenerationStep.TEXT, byteArrayOf(0xE2.toByte())),
            NativeGenerationStep(NativeGenerationStep.COMPLETED, ByteArray(0)),
        )
        val failedEvents = failed.manager.generate(generationRequest()).toList()
        assertEquals(
            GenerationEvent.Failed(1L, ModelRuntimeError.InvalidUtf8, ""),
            failedEvents.last(),
        )

        val stopped = fixture()
        stopped.manager.load(MODEL_A)
        stopped.native.steps += listOf(
            NativeGenerationStep(NativeGenerationStep.TEXT, byteArrayOf(0xE2.toByte())),
            NativeGenerationStep(NativeGenerationStep.STOPPED, ByteArray(0)),
        )
        val stoppedEvents = stopped.manager.generate(generationRequest()).toList()
        assertEquals(GenerationEvent.Stopped(1L, ""), stoppedEvents.last())
    }

    @Test
    fun cancellationAfterNativeNextDiscardsLateTextAndStillFinishes() = runTest {
        val fixture = fixture()
        fixture.manager.load(MODEL_A)
        lateinit var generationJob: Job
        fixture.native.onNext = { _, _ ->
            generationJob.cancel()
            textStep("late")
        }
        val events = mutableListOf<GenerationEvent>()

        generationJob = launch {
            fixture.manager.generate(generationRequest()).toList(events)
        }
        advanceUntilIdle()

        assertTrue(generationJob.isCancelled)
        assertEquals(listOf<GenerationEvent>(GenerationEvent.Started(1L)), events)
        assertEquals(listOf(1L), fixture.native.finishedGenerationIds)
        assertTrue(fixture.native.activeGenerationIds.isEmpty())
        assertEquals(ModelRuntimeStatus.Ready, fixture.manager.state.value.status)
    }

    @Test
    fun stopDuringNativeNextDiscardsTheLateResultAndAllowsANewGeneration() = runBlocking {
        val fixture = fixtureOnDispatchers(Dispatchers.IO, Dispatchers.IO)
        fixture.manager.load(MODEL_A)
        val nextEntered = CountDownLatch(1)
        val releaseNext = CountDownLatch(1)
        fixture.native.onNext = { _, _ ->
            nextEntered.countDown()
            assertTrue("Timed out waiting to release native next", releaseNext.await(5, TimeUnit.SECONDS))
            textStep("late")
        }
        val firstEvents = Collections.synchronizedList(mutableListOf<GenerationEvent>())
        val firstJob = launch(Dispatchers.IO) {
            fixture.manager.generate(generationRequest()).toList(firstEvents)
        }

        assertTrue(nextEntered.await(5, TimeUnit.SECONDS))
        fixture.manager.stopGeneration()
        assertTrue(fixture.native.events.contains("stop:1:1"))
        releaseNext.countDown()
        withTimeout(5_000) { firstJob.join() }

        assertEquals(GenerationEvent.Started(1L), firstEvents.first())
        assertEquals(GenerationEvent.Stopped(1L, ""), firstEvents.last())
        assertFalse(firstEvents.any { it is GenerationEvent.Text })

        fixture.native.onNext = null
        fixture.native.steps += listOf(
            textStep("fresh"),
            NativeGenerationStep(NativeGenerationStep.COMPLETED, ByteArray(0)),
        )
        val secondEvents = fixture.manager.generate(generationRequest()).toList()
        assertEquals(GenerationEvent.Completed(2L, "fresh"), secondEvents.last())
        assertFalse(secondEvents.any { it is GenerationEvent.Text && it.text == "late" })
    }

    @Test
    fun unloadStopsAndWaitsForNativeCleanupBeforeReleasingTheModel() = runBlocking {
        val fixture = fixtureOnDispatchers(Dispatchers.IO, Dispatchers.IO)
        fixture.manager.load(MODEL_A)
        val nextEntered = CountDownLatch(1)
        val stopCalled = CountDownLatch(1)
        val releaseNext = CountDownLatch(1)
        fixture.native.onNext = { _, _ ->
            nextEntered.countDown()
            assertTrue(releaseNext.await(5, TimeUnit.SECONDS))
            textStep("late")
        }
        fixture.native.onStop = { _, _ ->
            stopCalled.countDown()
            true
        }
        val generationJob = launch(Dispatchers.IO) {
            fixture.manager.generate(generationRequest()).toList()
        }
        assertTrue(nextEntered.await(5, TimeUnit.SECONDS))

        val unloadJob = async(Dispatchers.IO) { fixture.manager.unload() }
        assertTrue(stopCalled.await(5, TimeUnit.SECONDS))
        assertFalse(unloadJob.isCompleted)
        assertTrue(fixture.native.activeHandles.contains(1L))

        releaseNext.countDown()
        val result = withTimeout(5_000) { unloadJob.await() }
        generationJob.join()

        assertEquals(ModelRuntimeResult.Unloaded(MODEL_A), result)
        assertTrue(fixture.native.activeHandles.isEmpty())
        assertTrue(fixture.native.activeGenerationIds.isEmpty())
        assertEquals(ModelRuntimeStatus.NotLoaded, fixture.manager.state.value.status)
        assertTrue(
            fixture.native.events.indexOf("finish:1:1") < fixture.native.events.indexOf("unload:1"),
        )
    }

    private fun TestScope.fixture(
        activeModelId: String? = MODEL_A,
        availableModelIds: Set<String> = setOf(MODEL_A, MODEL_B),
        preflightStatus: RamPreflightStatus = RamPreflightStatus.Unverified,
    ): Fixture = fixtureOnDispatchers(
        nativeDispatcher = StandardTestDispatcher(testScheduler),
        stopDispatcher = StandardTestDispatcher(testScheduler),
        activeModelId = activeModelId,
        availableModelIds = availableModelIds,
        preflightStatus = preflightStatus,
    )

    private fun fixtureOnDispatchers(
        nativeDispatcher: CoroutineDispatcher,
        stopDispatcher: CoroutineDispatcher,
        activeModelId: String? = MODEL_A,
        availableModelIds: Set<String> = setOf(MODEL_A, MODEL_B),
        preflightStatus: RamPreflightStatus = RamPreflightStatus.Unverified,
    ): Fixture {
        val native = FakeNativeModelRuntime()
        val preflight = FakeRamPreflight(preflightStatus)
        val manager = ModelRuntimeManager(
            modelRepository = FakeModelRepository(activeModelId),
            modelFileResolver = FakeModelFileResolver(availableModelIds),
            ramPreflight = preflight,
            nativeRuntime = native,
            nativeDispatcher = nativeDispatcher,
            stopDispatcher = stopDispatcher,
        )
        return Fixture(manager, native, preflight)
    }

    private fun generationRequest(
        history: List<ChatMessage> = listOf(ChatMessage(ChatRole.Assistant, "previous answer")),
    ) = GenerationRequest(
        systemPrompt = "System",
        history = history,
        userMessage = "Question",
        contextLength = 2048,
        maxTokens = 128,
        temperature = 0.7F,
        topP = 0.9F,
        seed = 42L,
    )

    private fun textStep(text: String) = NativeGenerationStep(
        NativeGenerationStep.TEXT,
        text.toByteArray(Charsets.UTF_8),
    )

    private data class Fixture(
        val manager: ModelRuntimeManager,
        val native: FakeNativeModelRuntime,
        val preflight: FakeRamPreflight,
    )

    private class FakeModelRepository(activeModelId: String?) : ModelRepository {
        override val state = MutableStateFlow(ModelRepositoryState(activeModelId = activeModelId))

        override suspend fun refresh() = Unit

        override suspend fun selectActiveModel(modelId: String): ModelSelectionResult {
            error("Model selection is outside this runtime test")
        }
    }

    private class FakeModelFileResolver(
        private val availableModelIds: Set<String>,
    ) : AvailableModelFileResolver {
        override fun resolve(modelId: String): File? =
            modelId.takeIf(availableModelIds::contains)?.let { File("/models/$it.gguf") }
    }

    private class FakeRamPreflight(
        private val status: RamPreflightStatus,
    ) : RamPreflight {
        val checkedModelIds = mutableListOf<String?>()
        var beforeResult: suspend () -> Unit = {}

        override suspend fun check(modelId: String?): RamPreflightResult {
            checkedModelIds += modelId
            beforeResult()
            return RamPreflightResult(status)
        }
    }

    private class FakeNativeModelRuntime : NativeModelRuntime {
        val events = Collections.synchronizedList(mutableListOf<String>())
        val activeHandles = Collections.synchronizedSet(mutableSetOf<Long>())
        val activeGenerationIds = Collections.synchronizedSet(mutableSetOf<Long>())
        val finishedGenerationIds = Collections.synchronizedList(mutableListOf<Long>())
        val requests = Collections.synchronizedList(mutableListOf<GenerationRequest>())
        val steps = mutableListOf<NativeGenerationStep>()
        var onLoad: ((String) -> Long)? = null
        var onUnload: (Long) -> Boolean = { true }
        var onStart: ((Long, Long, GenerationRequest) -> Int)? = null
        var onNext: ((Long, Long) -> NativeGenerationStep)? = null
        var onStop: (Long, Long) -> Boolean = { _, _ -> true }
        var onFinish: (Long, Long) -> Boolean = { _, _ -> true }
        var nextCalls = 0
            private set
        var startCalls = 0
            private set
        private var nextHandle = 1L
        private var nextStepIndex = 0

        override fun loadModel(path: String): Long {
            val modelId = File(path).nameWithoutExtension
            events += "load:$modelId"
            val handle = onLoad?.invoke(path) ?: nextHandle++
            if (handle > 0L) activeHandles += handle
            return handle
        }

        override fun unloadModel(handle: Long): Boolean {
            events += "unload:$handle"
            val released = onUnload(handle)
            if (released) activeHandles -= handle
            return released
        }

        override fun startGeneration(
            handle: Long,
            generationId: Long,
            request: GenerationRequest,
        ): Int {
            events += "start:$handle:$generationId"
            requests += request
            startCalls++
            val removed = onStart?.invoke(handle, generationId, request) ?: 0
            activeGenerationIds += generationId
            return removed
        }

        override fun nextGeneration(handle: Long, generationId: Long): NativeGenerationStep {
            events += "next:$handle:$generationId"
            nextCalls++
            onNext?.let { return it(handle, generationId) }
            if (nextStepIndex < steps.size) {
                return steps[nextStepIndex++]
            }
            return NativeGenerationStep(NativeGenerationStep.COMPLETED, ByteArray(0))
        }

        override fun stopGeneration(handle: Long, generationId: Long): Boolean {
            events += "stop:$handle:$generationId"
            return onStop(handle, generationId)
        }

        override fun finishGeneration(handle: Long, generationId: Long): Boolean {
            events += "finish:$handle:$generationId"
            val finished = onFinish(handle, generationId)
            if (finished) {
                activeGenerationIds -= generationId
                finishedGenerationIds += generationId
            }
            return finished
        }
    }

    private companion object {
        const val MODEL_A = "qwen25_15b_q4km"
        const val MODEL_B = "huihui_qwen3_4b_q4km"
    }
}
