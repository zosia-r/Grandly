package pl.zpi.seniorassistant.feature.start.photos

import android.Manifest
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.Photo
import pl.zpi.seniorassistant.data.repository.PhotosRepository
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

private const val READ_MEDIA_IMAGES = Manifest.permission.READ_MEDIA_IMAGES

class PhotosScreenTest : ScreenTestBase() {

    private val repository = mockk<PhotosRepository>()
    private var backClicks = 0
    private var takePhotoClicks = 0
    private val openedPhotos = mutableListOf<Long>()

    private fun show(photos: List<Photo> = testPhotos(3)): PhotosViewModel {
        every { repository.observePhotos() } returns flowOf(photos)
        val viewModel = PhotosViewModel(repository)
        setScreen {
            PhotosScreen(
                onBackClick = { backClicks++ },
                onPhotoClick = { openedPhotos += it },
                onTakePhotoClick = { takePhotoClicks++ },
                viewModel = viewModel
            )
        }
        rule.waitForIdle()
        return viewModel
    }

    private fun assertGridShown() {
        rule.onNodeWithText(str(R.string.photos_all_title)).assertIsDisplayed()
        rule.onAllNodes(photoImage).onFirst().assertIsDisplayed()
    }

    @Test
    fun permissionAlreadyGranted_loadsPhotosWithoutAsking() {
        ctx.granted += READ_MEDIA_IMAGES

        show()

        assertTrue(registry.permissionRequests.isEmpty())
        verify(exactly = 1) { repository.observePhotos() }
        assertGridShown()
    }

    @Test
    fun permissionMissing_asksForReadMediaImages_andLoadsAfterGrant() {
        registry.permissionGranted = { true }

        show()

        assertEquals(listOf(READ_MEDIA_IMAGES), registry.permissionRequests)
        verify(exactly = 1) { repository.observePhotos() }
        assertGridShown()
    }

    @Test
    fun permissionDenied_showsMessageAndDoesNotLoad() {
        registry.permissionGranted = { false }

        show()

        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_try_again)).assertIsDisplayed()
        verify(exactly = 0) { repository.observePhotos() }
    }

    @Test
    fun retryAfterDenial_asksAgainAndLoadsWhenGranted() {
        registry.permissionGranted = { false }
        show()

        registry.permissionGranted = { true }
        rule.onNodeWithText(str(R.string.btn_photos_try_again)).performClick()
        rule.waitForIdle()

        assertEquals(listOf(READ_MEDIA_IMAGES, READ_MEDIA_IMAGES), registry.permissionRequests)
        verify(exactly = 1) { repository.observePhotos() }
        assertGridShown()
    }

    @Test
    fun retryDeniedAgain_staysOnPermissionMessage() {
        registry.permissionGranted = { false }
        show()

        rule.onNodeWithText(str(R.string.btn_photos_try_again)).performClick()
        rule.waitForIdle()

        assertEquals(2, registry.permissionRequests.size)
        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertIsDisplayed()
        verify(exactly = 0) { repository.observePhotos() }
    }

    @Test
    fun emptyLibrary_showsEmptyMessage() {
        ctx.granted += READ_MEDIA_IMAGES

        show(photos = emptyList())

        rule.onNodeWithText(str(R.string.photos_empty)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.photos_all_title)).assertDoesNotExist()
    }

    @Test
    fun whileLoading_showsProgressIndicatorThenGrid() {
        ctx.granted += READ_MEDIA_IMAGES
        val gate = CompletableDeferred<List<Photo>>()
        every { repository.observePhotos() } returns flow { emit(gate.await()) }
        val viewModel = PhotosViewModel(repository)
        rule.mainClock.autoAdvance = false
        setScreen { PhotosScreen(onBackClick = {}, viewModel = viewModel) }

        rule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()

        gate.complete(testPhotos(2))
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertGridShown()
        rule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()
    }

    @Test
    fun backButton_invokesOnBackClick() {
        ctx.granted += READ_MEDIA_IMAGES
        show()

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun backButton_worksWhenPermissionIsDenied() {
        registry.permissionGranted = { false }
        show()

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun clickingPhoto_reportsItsId() {
        ctx.granted += READ_MEDIA_IMAGES
        show()

        rule.onAllNodes(photoImage)[2].performClick()

        assertEquals(listOf(3L), openedPhotos)
    }

    @Test
    fun takePhoto_invokesCallbackFromGrid() {
        ctx.granted += READ_MEDIA_IMAGES
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
    }

    @Test
    fun takePhoto_worksFromEmptyState() {
        ctx.granted += READ_MEDIA_IMAGES
        show(photos = emptyList())

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
    }

    @Test
    fun takePhoto_worksFromPermissionDeniedState() {
        registry.permissionGranted = { false }
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
    }
}

@Config(sdk = [30], qualifiers = "w411dp-h1200dp")
class PhotosScreenLegacySdkTest : ScreenTestBase() {

    private val repository = mockk<PhotosRepository>()

    private fun show() {
        every { repository.observePhotos() } returns flowOf(testPhotos(2))
        val viewModel = PhotosViewModel(repository)
        setScreen { PhotosScreen(onBackClick = {}, viewModel = viewModel) }
        rule.waitForIdle()
    }

    @Test
    fun permissionMissing_asksForReadExternalStorage() {
        registry.permissionGranted = { true }

        show()

        assertEquals(listOf(Manifest.permission.READ_EXTERNAL_STORAGE), registry.permissionRequests)
        verify(exactly = 1) { repository.observePhotos() }
    }

    @Test
    fun readExternalStorageGranted_loadsWithoutAsking() {
        ctx.granted += Manifest.permission.READ_EXTERNAL_STORAGE

        show()

        assertTrue(registry.permissionRequests.isEmpty())
        verify(exactly = 1) { repository.observePhotos() }
    }

    @Test
    fun readMediaImagesAlone_isNotEnoughOnOlderAndroid() {
        ctx.granted += READ_MEDIA_IMAGES
        registry.permissionGranted = { false }

        show()

        assertEquals(listOf(Manifest.permission.READ_EXTERNAL_STORAGE), registry.permissionRequests)
        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertIsDisplayed()
    }

    @Test
    fun denial_showsPermissionMessage() {
        registry.permissionGranted = { false }

        show()

        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertIsDisplayed()
        verify(exactly = 0) { repository.observePhotos() }
    }
}
