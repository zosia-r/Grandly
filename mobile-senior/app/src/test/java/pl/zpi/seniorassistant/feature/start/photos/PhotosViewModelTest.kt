package pl.zpi.seniorassistant.feature.start.photos

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    @Test
    fun initialState_isLoadingAndRepositoryIsNotCalled() {
        val vm = viewModel()

        assertEquals(PhotosUiState.Loading, vm.uiState.value)
        coVerify(exactly = 0) { repository.getPhotos() }
    }

    @Test
    fun loadPhotos_nonEmptyList_publishesSuccessWithSameList() = runTest(dispatcher) {
        val photos = testPhotos(3)
        coEvery { repository.getPhotos() } returns photos
        val vm = viewModel()

        vm.loadPhotos()
        advanceUntilIdle()

        val state = vm.uiState.value as PhotosUiState.Success
        assertSame(photos, state.photos)
        coVerify(exactly = 1) { repository.getPhotos() }
    }

    @Test
    fun loadPhotos_emptyList_publishesEmpty() = runTest(dispatcher) {
        coEvery { repository.getPhotos() } returns emptyList()
        val vm = viewModel()

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(PhotosUiState.Empty, vm.uiState.value)
    }

    @Test
    fun loadPhotos_staysLoadingUntilRepositoryAnswers() = runTest(dispatcher) {
        val gate = CompletableDeferred<List<Photo>>()
        coEvery { repository.getPhotos() } coAnswers { gate.await() }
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
        coEvery { repository.getPhotos() } returns testPhotos(2)
        val vm = viewModel()
        val states = mutableListOf<PhotosUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.toList(states) }

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(listOf(PhotosUiState.Loading, PhotosUiState.Success(testPhotos(2))), states)
    }

    @Test
    fun loadPhotos_reloadAfterSuccess_goesThroughLoadingAgain() = runTest(dispatcher) {
        coEvery { repository.getPhotos() } returns testPhotos(1) andThen testPhotos(2)
        val vm = viewModel()
        vm.loadPhotos()
        advanceUntilIdle()
        val states = mutableListOf<PhotosUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.toList(states) }

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(
            listOf(
                PhotosUiState.Success(testPhotos(1)),
                PhotosUiState.Loading,
                PhotosUiState.Success(testPhotos(2))
            ),
            states
        )
    }

    @Test
    fun loadPhotos_afterNewPhotoIsAdded_showsUpdatedListNewestFirst() = runTest(dispatcher) {
        val before = testPhotos(2)
        val after = listOf(Photo(99L, "content://new", Long.MAX_VALUE)) + before
        coEvery { repository.getPhotos() } returns before andThen after
        val vm = viewModel()

        vm.loadPhotos()
        advanceUntilIdle()
        vm.loadPhotos()
        advanceUntilIdle()

        val photos = (vm.uiState.value as PhotosUiState.Success).photos
        assertEquals(99L, photos.first().id)
        assertEquals(3, photos.size)
    }

    @Test
    fun onPermissionDenied_publishesPermissionRequired() {
        val vm = viewModel()

        vm.onPermissionDenied()

        assertEquals(PhotosUiState.PermissionRequired, vm.uiState.value)
    }

    @Test
    fun onPermissionDenied_afterSuccess_overridesState() = runTest(dispatcher) {
        coEvery { repository.getPhotos() } returns testPhotos(2)
        val vm = viewModel()
        vm.loadPhotos()
        advanceUntilIdle()

        vm.onPermissionDenied()

        assertEquals(PhotosUiState.PermissionRequired, vm.uiState.value)
    }

    @Test
    fun loadPhotos_afterPermissionDenied_recoversToSuccess() = runTest(dispatcher) {
        coEvery { repository.getPhotos() } returns testPhotos(2)
        val vm = viewModel()
        vm.onPermissionDenied()

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(PhotosUiState.Success(testPhotos(2)), vm.uiState.value)
    }

    @Test
    fun loadPhotos_afterEmpty_canBecomeSuccess() = runTest(dispatcher) {
        coEvery { repository.getPhotos() } returns emptyList<Photo>() andThen testPhotos(1)
        val vm = viewModel()
        vm.loadPhotos()
        advanceUntilIdle()
        assertEquals(PhotosUiState.Empty, vm.uiState.value)

        vm.loadPhotos()
        advanceUntilIdle()

        assertEquals(PhotosUiState.Success(testPhotos(1)), vm.uiState.value)
    }

    @Test
    fun overlappingLoads_lastCompletedLoadWins() = runTest(dispatcher) {
        val first = CompletableDeferred<List<Photo>>()
        val second = CompletableDeferred<List<Photo>>()
        coEvery { repository.getPhotos() } coAnswers { first.await() } coAndThen { second.await() }
        val vm = viewModel()

        vm.loadPhotos()
        runCurrent()
        vm.loadPhotos()
        runCurrent()
        second.complete(testPhotos(2))
        runCurrent()
        first.complete(testPhotos(1))
        advanceUntilIdle()

        assertEquals(PhotosUiState.Success(testPhotos(1)), vm.uiState.value)
        coVerify(exactly = 2) { repository.getPhotos() }
    }

    @Test
    fun everyLoadCallsRepositoryOnce() = runTest(dispatcher) {
        coEvery { repository.getPhotos() } returns testPhotos(1)
        val vm = viewModel()

        repeat(3) {
            vm.loadPhotos()
            advanceUntilIdle()
        }

        coVerify(exactly = 3) { repository.getPhotos() }
    }
}
