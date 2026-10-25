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

class PhotosMessageLayoutTest : ScreenTestBase() {

    private var backClicks = 0
    private var permissionRequests = 0
    private var takePhotoClicks = 0

    private fun show(state: PhotosUiState) = setScreen {
        PhotosMessageLayout(
            state = state,
            onBackClick = { backClicks++ },
            onRequestPermission = { permissionRequests++ },
            onTakePhotoClick = { takePhotoClicks++ }
        )
    }

    private val loadingIndicator = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)

    @Test
    fun loading_showsProgressIndicatorAndNoMessages() {
        rule.mainClock.autoAdvance = false
        show(PhotosUiState.Loading)

        rule.onNode(loadingIndicator).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.photos_empty)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_photos_try_again)).assertDoesNotExist()
    }

    @Test
    fun empty_showsEmptyMessageOnly() {
        show(PhotosUiState.Empty)

        rule.onNodeWithText(str(R.string.photos_empty)).assertIsDisplayed()
        rule.onNode(loadingIndicator).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_photos_try_again)).assertDoesNotExist()
    }

    @Test
    fun permissionRequired_showsMessageAndRetryButton() {
        show(PhotosUiState.PermissionRequired)

        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_try_again)).assertIsDisplayed()
        rule.onNode(loadingIndicator).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.photos_empty)).assertDoesNotExist()
    }

    @Test
    fun permissionRequired_retryButtonRequestsPermission() {
        show(PhotosUiState.PermissionRequired)

        rule.onNodeWithText(str(R.string.btn_photos_try_again)).performClick()
        rule.onNodeWithText(str(R.string.btn_photos_try_again)).performClick()

        assertEquals(2, permissionRequests)
        assertEquals(0, takePhotoClicks)
        assertEquals(0, backClicks)
    }

    @Test
    fun success_rendersNoMessage_becauseGalleryHandlesIt() {
        show(PhotosUiState.Success(testPhotos(2)))

        rule.onNode(loadingIndicator).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.photos_empty)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.photos_permission_needed)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.photos_title)).assertIsDisplayed()
    }

    @Test
    fun empty_showsTitleBackButtonAndTakePhotoButton() {
        show(PhotosUiState.Empty)

        rule.onNodeWithText(str(R.string.photos_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_take)).assertIsDisplayed()
    }

    @Test
    fun permissionRequired_showsTitleBackButtonAndTakePhotoButton() {
        show(PhotosUiState.PermissionRequired)

        rule.onNodeWithText(str(R.string.photos_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_take)).assertIsDisplayed()
    }

    @Test
    fun loading_showsTitleBackButtonAndTakePhotoButton() {
        rule.mainClock.autoAdvance = false
        show(PhotosUiState.Loading)

        rule.onNodeWithText(str(R.string.photos_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_take)).assertIsDisplayed()
    }

    @Test
    fun backButton_invokesOnBackClick() {
        show(PhotosUiState.Empty)

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
        assertEquals(0, takePhotoClicks)
    }

    @Test
    fun takePhotoButton_invokesOnTakePhotoClick() {
        show(PhotosUiState.Empty)

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
        assertEquals(0, backClicks)
    }

    @Test
    fun takePhotoButton_worksInPermissionRequiredStateToo() {
        show(PhotosUiState.PermissionRequired)

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
        assertEquals(0, permissionRequests)
    }
}
