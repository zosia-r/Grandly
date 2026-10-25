package pl.zpi.seniorassistant.feature.start.photos

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.result.ActivityResult
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.Photo
import pl.zpi.seniorassistant.data.repository.PhotosRepository
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

private const val READ_MEDIA_IMAGES = Manifest.permission.READ_MEDIA_IMAGES

class PhotosScreenTest : ScreenTestBase() {

    private val repository = mockk<PhotosRepository>()
    private var backClicks = 0

    private fun show(photos: List<Photo> = testPhotos(3)): PhotosViewModel {
        coEvery { repository.getPhotos() } returns photos
        val viewModel = PhotosViewModel(repository)
        setScreen { PhotosScreen(onBackClick = { backClicks++ }, viewModel = viewModel) }
        rule.waitForIdle()
        return viewModel
    }

    private fun assertGalleryShown() {
        rule.onNodeWithText(str(R.string.btn_photos_all)).assertIsDisplayed()
        rule.onAllNodes(photoImage).onFirst().assertIsDisplayed()
    }

    @Test
    fun permissionAlreadyGranted_loadsPhotosWithoutAsking() {
        ctx.granted += READ_MEDIA_IMAGES

        show()

        assertTrue(registry.permissionRequests.isEmpty())
        coVerify(exactly = 1) { repository.getPhotos() }
        assertGalleryShown()
    }

    @Test
    fun permissionMissing_asksForReadMediaImages_andLoadsAfterGrant() {
        registry.permissionGranted = { true }

        show()

        assertEquals(listOf(READ_MEDIA_IMAGES), registry.permissionRequests)
        coVerify(exactly = 1) { repository.getPhotos() }
        assertGalleryShown()
    }

    @Test
    fun permissionDenied_showsMessageAndDoesNotLoad() {
        registry.permissionGranted = { false }

        show()

        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_try_again)).assertIsDisplayed()
        coVerify(exactly = 0) { repository.getPhotos() }
    }

    @Test
    fun retryAfterDenial_asksAgainAndLoadsWhenGranted() {
        registry.permissionGranted = { false }
        show()

        registry.permissionGranted = { true }
        rule.onNodeWithText(str(R.string.btn_photos_try_again)).performClick()
        rule.waitForIdle()

        assertEquals(listOf(READ_MEDIA_IMAGES, READ_MEDIA_IMAGES), registry.permissionRequests)
        coVerify(exactly = 1) { repository.getPhotos() }
        assertGalleryShown()
    }

    @Test
    fun retryDeniedAgain_staysOnPermissionMessage() {
        registry.permissionGranted = { false }
        show()

        rule.onNodeWithText(str(R.string.btn_photos_try_again)).performClick()
        rule.waitForIdle()

        assertEquals(2, registry.permissionRequests.size)
        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertIsDisplayed()
        coVerify(exactly = 0) { repository.getPhotos() }
    }

    @Test
    fun emptyLibrary_showsEmptyMessage() {
        ctx.granted += READ_MEDIA_IMAGES

        show(photos = emptyList())

        rule.onNodeWithText(str(R.string.photos_empty)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_all)).assertDoesNotExist()
    }

    @Test
    fun whileLoading_showsProgressIndicatorThenGallery() {
        ctx.granted += READ_MEDIA_IMAGES
        val gate = CompletableDeferred<List<Photo>>()
        coEvery { repository.getPhotos() } coAnswers { gate.await() }
        val viewModel = PhotosViewModel(repository)
        rule.mainClock.autoAdvance = false
        setScreen { PhotosScreen(onBackClick = {}, viewModel = viewModel) }

        rule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()

        gate.complete(testPhotos(2))
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertGalleryShown()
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
    fun takePhoto_launchesTheStillImageCameraIntent() {
        ctx.granted += READ_MEDIA_IMAGES
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        val intent = registry.intentRequests.single()
        assertEquals(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, intent.action)
    }

    @Test
    fun afterReturningFromCamera_photosAreReloaded() {
        ctx.granted += READ_MEDIA_IMAGES
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()
        rule.waitForIdle()

        coVerify(exactly = 2) { repository.getPhotos() }
        assertGalleryShown()
    }

    @Test
    fun cameraResultOk_alsoReloadsPhotos() {
        ctx.granted += READ_MEDIA_IMAGES
        registry.activityResult = { ActivityResult(Activity.RESULT_OK, null) }
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()
        rule.waitForIdle()

        coVerify(exactly = 2) { repository.getPhotos() }
    }

    @Test
    fun newPhotoTakenWithCamera_appearsAfterReload() {
        ctx.granted += READ_MEDIA_IMAGES
        val before = testPhotos(1)
        val after = testPhotos(2)
        coEvery { repository.getPhotos() } returns before andThen after
        val viewModel = PhotosViewModel(repository)
        setScreen { PhotosScreen(onBackClick = {}, viewModel = viewModel) }
        rule.waitForIdle()
        val nextArrow = rule.onNodeWithContentDescription(str(R.string.btn_photos_next))
        nextArrow.assertDoesNotExist()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()
        rule.waitForIdle()

        assertEquals(PhotosUiState.Success(after), viewModel.uiState.value)
        nextArrow.assertIsDisplayed()
    }

    @Test
    fun takePhoto_worksFromEmptyState() {
        ctx.granted += READ_MEDIA_IMAGES
        show(photos = emptyList())

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, registry.intentRequests.size)
    }

    @Test
    fun takePhoto_worksFromPermissionDeniedState() {
        registry.permissionGranted = { false }
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, registry.intentRequests.single().action)
    }

    @Test
    fun noCameraApp_showsToastAndDoesNotReload() {
        ctx.granted += READ_MEDIA_IMAGES
        registry.onLaunchHook = { input ->
            if (input is Intent) throw ActivityNotFoundException("no camera")
        }
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()
        rule.waitForIdle()

        assertEquals(str(R.string.photos_camera_not_found), ShadowToast.getTextOfLatestToast())
        coVerify(exactly = 1) { repository.getPhotos() }
    }

    @Test
    fun cameraAvailable_showsNoToast() {
        ctx.granted += READ_MEDIA_IMAGES
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()
        rule.waitForIdle()

        assertNull(ShadowToast.getLatestToast())
    }
}

@Config(sdk = [30], qualifiers = "w411dp-h1200dp")
class PhotosScreenLegacySdkTest : ScreenTestBase() {

    private val repository = mockk<PhotosRepository>()

    private fun show() {
        coEvery { repository.getPhotos() } returns testPhotos(2)
        val viewModel = PhotosViewModel(repository)
        setScreen { PhotosScreen(onBackClick = {}, viewModel = viewModel) }
        rule.waitForIdle()
    }

    @Test
    fun permissionMissing_asksForReadExternalStorage() {
        registry.permissionGranted = { true }

        show()

        assertEquals(listOf(Manifest.permission.READ_EXTERNAL_STORAGE), registry.permissionRequests)
        coVerify(exactly = 1) { repository.getPhotos() }
    }

    @Test
    fun readExternalStorageGranted_loadsWithoutAsking() {
        ctx.granted += Manifest.permission.READ_EXTERNAL_STORAGE

        show()

        assertTrue(registry.permissionRequests.isEmpty())
        coVerify(exactly = 1) { repository.getPhotos() }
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
        coVerify(exactly = 0) { repository.getPhotos() }
    }
}
