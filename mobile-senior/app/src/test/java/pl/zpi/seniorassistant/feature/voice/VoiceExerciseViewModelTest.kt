package pl.zpi.seniorassistant.feature.voice

import pl.zpi.seniorassistant.data.audio.RecordingQualityChecker
import pl.zpi.seniorassistant.data.audio.WavRecorder
import pl.zpi.seniorassistant.data.model.VoiceRecording
import pl.zpi.seniorassistant.data.model.VoiceSession
import pl.zpi.seniorassistant.data.model.VoiceVariant
import pl.zpi.seniorassistant.data.repository.VoiceRecordingRepository
import pl.zpi.seniorassistant.data.repository.VoiceUploadScheduler
import pl.zpi.seniorassistant.data.model.QualityIssue
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import pl.zpi.seniorassistant.data.repository.VoiceReminderRepository
import pl.zpi.seniorassistant.data.repository.VoiceRepository
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceExerciseViewModelTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val recorder = mockk<WavRecorder>()
    private val checker = mockk<RecordingQualityChecker>()
    private val repository = mockk<VoiceRepository>()
    private val scheduler = mockk<VoiceUploadScheduler>()
    private val reminderRepository = mockk<VoiceReminderRepository>()

    private fun recording(id: String, task: String, params: Map<String, Any>) = VoiceRecording(
        id = id,
        variant = VoiceVariant("v-$id", task, "${task}_CODE", "Polecenie $task", params)
    )

    private val session = VoiceSession(
        id = "session-1",
        status = "CREATED",
        recordings = listOf(
            recording("r1", "SFT", mapOf("time_limit_s" to 60.0)),
            recording("r2", "PFT", mapOf("time_limit_s" to 60.0)),
            recording("r3", "CTD", mapOf("image_key" to "ctd_picnic", "min_s" to 15.0, "max_s" to 180.0))
        )
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { repository.startSession() } returns session
        every { recorder.start(any()) } answers { folder.newFile() }
        coEvery { recorder.stop() } answers { folder.newFile().also { it.writeBytes(ByteArray(10)) } }
        every { recorder.durationSeconds(any()) } returns 30.0
        every { recorder.release() } just Runs
        every { checker.check(any(), any()) } returns null
        every { scheduler.enqueue(any(), any()) } just Runs
        every { reminderRepository.markCompleted() } just Runs
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() =
        VoiceExerciseViewModel(VoiceRecordingRepository(recorder, checker, scheduler), repository, reminderRepository, dispatcher)

    private suspend fun VoiceExerciseViewModel.awaitPhase(predicate: (TaskPhase) -> Boolean) {
        uiState.first { predicate(it.phase) }
    }

    private suspend fun TestScope.runTaskToCompleted(vm: VoiceExerciseViewModel, seconds: Long = 60) {
        vm.onInstructionRead()
        vm.onStartClick()
        runCurrent()
        advanceTimeBy(seconds * 1000)
        runCurrent()
        vm.awaitPhase { it == TaskPhase.Completed }
    }

    @Test
    fun init_loadsSessionAndBuildsTasks() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadError)
        assertEquals("session-1", state.sessionId)
        assertEquals(3, state.tasks.size)
        assertEquals(0, state.currentIndex)
        assertEquals(TaskPhase.ReadingInstruction, state.phase)
        assertEquals(60, state.secondsLeft)
        assertFalse(state.isExerciseFinished)
    }

    @Test
    fun init_failedLoadSetsErrorAndRetrySucceeds() = runTest(dispatcher) {
        coEvery { repository.startSession() } returns null
        val vm = createViewModel()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.loadError)
        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.tasks.isEmpty())

        coEvery { repository.startSession() } returns session
        vm.loadSession()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.loadError)
        assertEquals(3, vm.uiState.value.tasks.size)
    }

    @Test
    fun init_emptySessionIsAnError() = runTest(dispatcher) {
        coEvery { repository.startSession() } returns session.copy(recordings = emptyList())
        val vm = createViewModel()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.loadError)
    }

    @Test
    fun init_unknownTaskIsAnError() = runTest(dispatcher) {
        coEvery { repository.startSession() } returns session.copy(
            recordings = listOf(recording("r1", "XYZ", emptyMap()))
        )
        val vm = createViewModel()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.loadError)
    }

    @Test
    fun onInstructionRead_movesToReadyToStartOnlyFromReading() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onInstructionRead()
        assertEquals(TaskPhase.ReadyToStart, vm.uiState.value.phase)

        vm.onStartClick()
        runCurrent()
        vm.onInstructionRead()
        assertEquals(TaskPhase.Running, vm.uiState.value.phase)
    }

    @Test
    fun onStartClick_isIgnoredBeforeInstructionIsRead() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onStartClick()
        runCurrent()

        assertEquals(TaskPhase.ReadingInstruction, vm.uiState.value.phase)
        verify(exactly = 0) { recorder.start(any()) }
    }

    @Test
    fun onStartClick_startsRecordingAndCountsDown() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onInstructionRead()

        vm.onStartClick()
        runCurrent()
        assertEquals(TaskPhase.Running, vm.uiState.value.phase)
        assertEquals(60, vm.uiState.value.secondsLeft)
        verify(exactly = 1) { recorder.start(any()) }

        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(50, vm.uiState.value.secondsLeft)
    }

    @Test
    fun finishedTask_withGoodRecording_isCompleted() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        runTaskToCompleted(vm)

        assertEquals(TaskPhase.Completed, vm.uiState.value.phase)
        assertEquals(0, vm.uiState.value.secondsLeft)
        coVerify(exactly = 1) { recorder.stop() }
    }

    @Test
    fun finishedTask_withRejectedRecording_isRejectedAndFileDeleted() = runTest(dispatcher) {
        val recorded = folder.newFile().also { it.writeBytes(ByteArray(10)) }
        coEvery { recorder.stop() } returns recorded
        every { checker.check(any(), any()) } returns QualityIssue.TOO_QUIET
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onInstructionRead()
        vm.onStartClick()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        vm.awaitPhase { it is TaskPhase.Rejected }

        assertEquals(TaskPhase.Rejected(QualityIssue.TOO_QUIET), vm.uiState.value.phase)
        assertFalse(recorded.exists())
    }

    @Test
    fun finishedTask_withoutFile_isRejectedAsSilence() = runTest(dispatcher) {
        coEvery { recorder.stop() } returns null
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onInstructionRead()
        vm.onStartClick()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        vm.awaitPhase { it is TaskPhase.Rejected }

        assertEquals(TaskPhase.Rejected(QualityIssue.SILENCE), vm.uiState.value.phase)
    }

    @Test
    fun rejectedTask_canBeRetried() = runTest(dispatcher) {
        every { checker.check(any(), any()) } returns QualityIssue.SILENCE
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onInstructionRead()
        vm.onStartClick()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        vm.awaitPhase { it is TaskPhase.Rejected }

        every { checker.check(any(), any()) } returns null
        vm.onStartClick()
        runCurrent()

        assertEquals(TaskPhase.Running, vm.uiState.value.phase)
        assertEquals(60, vm.uiState.value.secondsLeft)
        verify(exactly = 2) { recorder.start(any()) }

        advanceTimeBy(60_000)
        runCurrent()
        vm.awaitPhase { it == TaskPhase.Completed }
        assertEquals(TaskPhase.Completed, vm.uiState.value.phase)
    }

    @Test
    fun onNextTask_isIgnoredUnlessTaskIsCompleted() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onNextTask()

        assertEquals(0, vm.uiState.value.currentIndex)
        assertEquals(TaskPhase.ReadingInstruction, vm.uiState.value.phase)
    }

    @Test
    fun onNextTask_movesToNextTaskWithItsOwnTime() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        runTaskToCompleted(vm)

        vm.onNextTask()

        val state = vm.uiState.value
        assertEquals(1, state.currentIndex)
        assertEquals(TaskPhase.ReadingInstruction, state.phase)
        assertEquals(60, state.secondsLeft)
        assertFalse(state.isExerciseFinished)
        verify(exactly = 0) { scheduler.enqueue(any(), any()) }
    }

    @Test
    fun onFinishEarly_isIgnoredForTasksWithFixedTime() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        vm.onInstructionRead()
        vm.onStartClick()
        runCurrent()
        advanceTimeBy(30_000)
        runCurrent()

        vm.onFinishEarly()
        runCurrent()

        assertEquals(TaskPhase.Running, vm.uiState.value.phase)
        coVerify(exactly = 0) { recorder.stop() }
    }

    private suspend fun TestScope.goToCtd(vm: VoiceExerciseViewModel) {
        runTaskToCompleted(vm)
        vm.onNextTask()
        runTaskToCompleted(vm)
        vm.onNextTask()
        vm.onInstructionRead()
        vm.onStartClick()
        runCurrent()
    }

    @Test
    fun ctd_startsWithItsOwnMaximumTime() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()

        goToCtd(vm)

        assertEquals(2, vm.uiState.value.currentIndex)
        assertEquals(TaskPhase.Running, vm.uiState.value.phase)
        assertEquals(180, vm.uiState.value.secondsLeft)
    }

    @Test
    fun ctd_cannotBeFinishedBeforeMinimumTime() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        goToCtd(vm)
        advanceTimeBy(10_000)
        runCurrent()

        vm.onFinishEarly()
        runCurrent()

        assertEquals(TaskPhase.Running, vm.uiState.value.phase)
        coVerify(exactly = 2) { recorder.stop() }
    }

    @Test
    fun ctd_canBeFinishedAfterMinimumTime() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        goToCtd(vm)
        advanceTimeBy(15_000)
        runCurrent()

        vm.onFinishEarly()
        runCurrent()
        vm.awaitPhase { it == TaskPhase.Completed }

        assertEquals(TaskPhase.Completed, vm.uiState.value.phase)
        coVerify(exactly = 3) { recorder.stop() }
        assertEquals(165, vm.uiState.value.secondsLeft)
    }

    @Test
    fun ctd_finishedEarlyIsNotFinishedAgainByTheTimer() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        goToCtd(vm)
        advanceTimeBy(20_000)
        runCurrent()
        vm.onFinishEarly()
        runCurrent()
        vm.awaitPhase { it == TaskPhase.Completed }

        advanceTimeBy(200_000)
        runCurrent()

        coVerify(exactly = 3) { recorder.stop() }
    }

    @Test
    fun lastTask_onNextTask_schedulesUploadMarksReminderAndFinishes() = runTest(dispatcher) {
        val vm = createViewModel()
        advanceUntilIdle()
        goToCtd(vm)
        advanceTimeBy(20_000)
        runCurrent()
        vm.onFinishEarly()
        runCurrent()
        vm.awaitPhase { it == TaskPhase.Completed }

        vm.onNextTask()

        assertTrue(vm.uiState.value.isExerciseFinished)
        verify(exactly = 1) {
            scheduler.enqueue(
                "session-1",
                match<List<Pair<String, File>>> { list -> list.map { it.first } == listOf("r1", "r2", "r3") }
            )
        }
        verify(exactly = 1) { reminderRepository.markCompleted() }
    }

    @Test
    fun retriedTask_keepsOnlyTheAcceptedRecordingForUpload() = runTest(dispatcher) {
        every { checker.check(any(), any()) } returnsMany listOf(QualityIssue.SILENCE, null, null, null)
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onInstructionRead()
        vm.onStartClick()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        vm.awaitPhase { it is TaskPhase.Rejected }
        vm.onStartClick()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        vm.awaitPhase { it == TaskPhase.Completed }
        vm.onNextTask()
        runTaskToCompleted(vm)
        vm.onNextTask()
        vm.onInstructionRead()
        vm.onStartClick()
        runCurrent()
        advanceTimeBy(20_000)
        runCurrent()
        vm.onFinishEarly()
        runCurrent()
        vm.awaitPhase { it == TaskPhase.Completed }
        vm.onNextTask()

        verify(exactly = 1) {
            scheduler.enqueue(
                "session-1",
                match<List<Pair<String, File>>> { it.size == 3 && it.all { pair -> pair.second.exists() } }
            )
        }
    }
}
