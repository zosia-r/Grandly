package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.Photo
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class PhotosRouteScreensTest : ScreenTestBase() {

    private val photosFlow = MutableStateFlow<List<Photo>?>(testPhotos(3))
    private val photoFlow = MutableStateFlow<Photo?>(testPhotos(3)[1])

    private var backClicks = 0
    private var takePhotoClicks = 0
    private val openedPhotos = mutableListOf<Long>()

    private fun showViewer(initialPhotoId: Long = 1L) {
        val viewModel = mockk<PhotosViewerViewModel>(relaxed = true) {
            every { photos } returns photosFlow
            every { this@mockk.initialPhotoId } returns initialPhotoId
            every { contactPicker } returns MutableStateFlow(null)
            every { sendResult } returns MutableStateFlow(null)
        }
        setScreen {
            PhotosViewerScreen(
                onBackClick = { backClicks++ },
                onPhotoClick = { openedPhotos += it },
                onTakePhotoClick = { takePhotoClicks++ },
                viewModel = viewModel
            )
        }
    }

    private fun showFullscreen() {
        val viewModel = mockk<PhotosFullscreenViewModel>(relaxed = true) {
            every { photo } returns photoFlow
        }
        setScreen {
            PhotosFullscreenScreen(
                onReturnClick = { backClicks++ },
                viewModel = viewModel
            )
        }
    }

    private fun previousArrow() = rule.onNodeWithContentDescription(str(R.string.btn_photos_previous))
    private fun nextArrow() = rule.onNodeWithContentDescription(str(R.string.btn_photos_next))

    @Test
    fun viewer_startsOnTheGivenPhoto() {
        showViewer(initialPhotoId = 3L)

        rule.onNodeWithText(str(R.string.photos_title)).assertIsDisplayed()
        previousArrow().assertIsDisplayed()
        nextArrow().assertDoesNotExist()
    }

    @Test
    fun viewer_startsOnTheFirstPhoto() {
        showViewer(initialPhotoId = 1L)

        previousArrow().assertDoesNotExist()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun viewer_unknownPhotoId_startsOnTheFirstPhoto() {
        showViewer(initialPhotoId = 999L)

        previousArrow().assertDoesNotExist()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun viewer_backButton_invokesOnBackClick() {
        showViewer()

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun viewer_sendPhotoButton_invokesOnSendPhotoClicked() {
        showViewer()

        rule.onNodeWithText(str(R.string.btn_photos_send)).performClick()
    }

    @Test
    fun viewer_clickingPhoto_reportsTheCurrentPhotoId() {
        showViewer(initialPhotoId = 2L)

        rule.onAllNodes(photoImage).onFirst().performClick()

        assertEquals(listOf(2L), openedPhotos)
    }

    @Test
    fun viewer_takePhoto_invokesCallback() {
        showViewer()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
    }

    @Test
    fun viewer_whilePhotosAreNotLoaded_showsNothing() {
        photosFlow.value = null

        showViewer()

        rule.onNodeWithText(str(R.string.photos_title)).assertDoesNotExist()
    }

    @Test
    fun viewer_withEmptyList_showsNothing() {
        photosFlow.value = emptyList()

        showViewer()

        rule.onNodeWithText(str(R.string.photos_title)).assertDoesNotExist()
    }

    @Test
    fun fullscreen_showsReturnButtonAndReturns() {
        showFullscreen()

        rule.onNodeWithText(str(R.string.btn_photos_return)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_return)).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun fullscreen_whilePhotoIsNotLoaded_showsNothing() {
        photoFlow.value = null

        showFullscreen()

        rule.onNodeWithText(str(R.string.btn_photos_return)).assertDoesNotExist()
    }
}
