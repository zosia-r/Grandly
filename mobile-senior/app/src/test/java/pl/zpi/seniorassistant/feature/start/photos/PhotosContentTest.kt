package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class PhotosContentTest : ScreenTestBase() {

    private var backClicks = 0
    private var permissionRequests = 0
    private var takePhotoClicks = 0

    private fun show(state: PhotosUiState) = setScreen {
        PhotosContent(
            state = state,
            onBackClick = { backClicks++ },
            onRequestPermission = { permissionRequests++ },
            onTakePhotoClick = { takePhotoClicks++ }
        )
    }

    @Test
    fun success_rendersGalleryWithViewerControls() {
        show(PhotosUiState.Success(testPhotos(3)))

        rule.onNodeWithText(str(R.string.btn_photos_all)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.photos_empty)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertDoesNotExist()
    }

    @Test
    fun empty_rendersMessageLayout() {
        show(PhotosUiState.Empty)

        rule.onNodeWithText(str(R.string.photos_empty)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_all)).assertDoesNotExist()
    }

    @Test
    fun permissionRequired_rendersMessageLayout() {
        show(PhotosUiState.PermissionRequired)

        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_all)).assertDoesNotExist()
    }

    @Test
    fun loading_rendersMessageLayoutWithProgress() {
        rule.mainClock.autoAdvance = false
        show(PhotosUiState.Loading)

        rule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_all)).assertDoesNotExist()
    }

    @Test
    fun permissionRetry_isWiredToOnRequestPermission() {
        show(PhotosUiState.PermissionRequired)

        rule.onNodeWithText(str(R.string.btn_photos_try_again)).performClick()

        assertEquals(1, permissionRequests)
    }

    @Test
    fun takePhoto_isWiredInMessageLayout() {
        show(PhotosUiState.Empty)

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
    }

    @Test
    fun takePhoto_isWiredInGallery() {
        show(PhotosUiState.Success(testPhotos(2)))

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
    }

    @Test
    fun back_isWiredInMessageLayout() {
        show(PhotosUiState.Empty)

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun back_isWiredInGallery() {
        show(PhotosUiState.Success(testPhotos(2)))

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
    }
}
