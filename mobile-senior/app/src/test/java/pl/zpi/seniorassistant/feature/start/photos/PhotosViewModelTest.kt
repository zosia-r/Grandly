package pl.zpi.seniorassistant.feature.start.photos

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import pl.zpi.seniorassistant.data.model.Photo
import pl.zpi.seniorassistant.data.repository.PhotosRepository

@OptIn(ExperimentalCoroutinesApi::class)
class PhotosViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<PhotosRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = PhotosViewModel(repository)

    private fun neverEnding(photos: List<Photo>) = flow {
        emit(photos)
        awaitCancellation()
    }

    @Test
    fun initialState_isLoadingAndRepositoryIsNotObserved() {
        val vm = viewModel()

        assertEquals(PhotosUiState.Loading, vm.uiState.value)
        verify(exactly = 0) { repository.observePhotos() }
    }

    @Test
    fun loadPhotos_nonEmptyList_publishesSuccessWithSameList() = runTest(dispatcher) {
        val photos = testPhotos(3)
        every { repository.observePhotos() } returns flowOf(photos)
        val vm = viewModel()

        vm.loadPhotos()
        advanceUntilIdle()

        val state = vm.uiState.value as PhotosUiState.Success
        assertSame(photos, state.photos)
    }

    @Test
    fun loadPhotos_emptyList_publishesEmpty() = runTest(dispatcher) {
        every { repository.observePhotos() } returns flowOf(emptyList())
        val vm = viewModel()

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(PhotosUiState.Empty, vm.uiState.value)
    }

    @Test
    fun loadPhotos_staysLoadingUntilRepositoryAnswers() = runTest(dispatcher) {
        val gate = CompletableDeferred<List<Photo>>()
        every { repository.observePhotos() } returns flow { emit(gate.await()) }
        val vm = viewModel()

        vm.loadPhotos()
        runCurrent()
        assertEquals(PhotosUiState.Loading, vm.uiState.value)

        gate.complete(testPhotos(1))
        advanceUntilIdle()
        assertEquals(PhotosUiState.Success(testPhotos(1)), vm.uiState.value)
    }

    @Test
    fun loadPhotos_firstLoad_emitsLoadingThenSuccess() = runTest(dispatcher) {
        every { repository.observePhotos() } returns flowOf(testPhotos(2))
        val vm = viewModel()
        val states = mutableListOf<PhotosUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.toList(states) }

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(listOf(PhotosUiState.Loading, PhotosUiState.Success(testPhotos(2))), states)
    }

    @Test
    fun loadPhotos_whileAlreadyObserving_doesNotObserveAgain() = runTest(dispatcher) {
        every { repository.observePhotos() } returns neverEnding(testPhotos(2))
        val vm = viewModel()

        vm.loadPhotos()
        advanceUntilIdle()
        vm.loadPhotos()
        advanceUntilIdle()

        verify(exactly = 1) { repository.observePhotos() }
        assertEquals(PhotosUiState.Success(testPhotos(2)), vm.uiState.value)
    }

    @Test
    fun libraryChange_updatesTheListWithoutGoingThroughLoading() = runTest(dispatcher) {
        val source = MutableSharedFlow<List<Photo>>(replay = 1)
        source.tryEmit(testPhotos(1))
        every { repository.observePhotos() } returns source
        val vm = viewModel()
        vm.loadPhotos()
        advanceUntilIdle()
        val states = mutableListOf<PhotosUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.toList(states) }

        source.tryEmit(testPhotos(2))
        advanceUntilIdle()

        assertEquals(
            listOf(
                PhotosUiState.Success(testPhotos(1)),
                PhotosUiState.Success(testPhotos(2))
            ),
            states
        )
    }

    @Test
    fun libraryChange_afterNewPhotoIsAdded_showsUpdatedListNewestFirst() = runTest(dispatcher) {
        val before = testPhotos(2)
        val after = listOf(Photo(99L, "content://new", Long.MAX_VALUE)) + before
        val source = MutableSharedFlow<List<Photo>>(replay = 1)
        source.tryEmit(before)
        every { repository.observePhotos() } returns source
        val vm = viewModel()

        vm.loadPhotos()
        advanceUntilIdle()
        source.tryEmit(after)
        advanceUntilIdle()

        val photos = (vm.uiState.value as PhotosUiState.Success).photos
        assertEquals(99L, photos.first().id)
        assertEquals(3, photos.size)
    }

    @Test
    fun libraryChange_toEmptyAndBack_followsTheLibrary() = runTest(dispatcher) {
        val source = MutableSharedFlow<List<Photo>>(replay = 1)
        source.tryEmit(emptyList())
        every { repository.observePhotos() } returns source
        val vm = viewModel()
        vm.loadPhotos()
        advanceUntilIdle()
        assertEquals(PhotosUiState.Empty, vm.uiState.value)

        source.tryEmit(testPhotos(1))
        advanceUntilIdle()

        assertEquals(PhotosUiState.Success(testPhotos(1)), vm.uiState.value)
    }

    @Test
    fun securityException_publishesPermissionRequired() = runTest(dispatcher) {
        every { repository.observePhotos() } returns flow { throw SecurityException("no permission") }
        val vm = viewModel()

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(PhotosUiState.PermissionRequired, vm.uiState.value)
    }

    @Test
    fun onPermissionDenied_publishesPermissionRequired() {
        val vm = viewModel()

        vm.onPermissionDenied()

        assertEquals(PhotosUiState.PermissionRequired, vm.uiState.value)
    }

    @Test
    fun onPermissionDenied_afterSuccess_overridesStateAndStopsObserving() = runTest(dispatcher) {
        val source = MutableSharedFlow<List<Photo>>(replay = 1)
        source.tryEmit(testPhotos(2))
        every { repository.observePhotos() } returns source
        val vm = viewModel()
        vm.loadPhotos()
        advanceUntilIdle()

        vm.onPermissionDenied()
        source.tryEmit(testPhotos(3))
        advanceUntilIdle()

        assertEquals(PhotosUiState.PermissionRequired, vm.uiState.value)
    }

    @Test
    fun loadPhotos_afterPermissionDenied_recoversToSuccess() = runTest(dispatcher) {
        every { repository.observePhotos() } returns flowOf(testPhotos(2))
        val vm = viewModel()
        vm.onPermissionDenied()

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(PhotosUiState.Success(testPhotos(2)), vm.uiState.value)
    }

    @Test
    fun loadPhotos_afterDenialWhileObserving_observesAgain() = runTest(dispatcher) {
        every { repository.observePhotos() } returns neverEnding(testPhotos(2))
        val vm = viewModel()
        vm.loadPhotos()
        advanceUntilIdle()
        vm.onPermissionDenied()

        vm.loadPhotos()
        advanceUntilIdle()

        verify(exactly = 2) { repository.observePhotos() }
        assertEquals(PhotosUiState.Success(testPhotos(2)), vm.uiState.value)
    }
}
