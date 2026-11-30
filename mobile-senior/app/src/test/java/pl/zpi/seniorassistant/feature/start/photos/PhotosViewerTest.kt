package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class PhotosViewerTest : ScreenTestBase() {

    private lateinit var pager: PagerState
    private var backClicks = 0
    private var sendPhotoClicks = 0
    private var photoClicks = 0
    private var takePhotoClicks = 0

    private fun show(count: Int = 3, initialPage: Int = 0) {
        val photos = testPhotos(count)
        setScreen {
            pager = rememberPagerState(initialPage = initialPage, pageCount = { photos.size })
            PhotosViewer(
                photos = photos,
                pagerState = pager,
                onBackClick = { backClicks++ },
                onSendPhotoClick = { sendPhotoClicks++ },
                onPhotoClick = { photoClicks++ },
                onTakePhotoClick = { takePhotoClicks++ }
            )
        }
    }

    private fun previousArrow() = rule.onNodeWithContentDescription(str(R.string.btn_photos_previous))
    private fun nextArrow() = rule.onNodeWithContentDescription(str(R.string.btn_photos_next))

    @Test
    fun showsTitleBackAndBottomButtons() {
        show()

        rule.onNodeWithText(str(R.string.photos_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_send)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_take)).assertIsDisplayed()
    }

    @Test
    fun sendPhotoButton_isToTheRightOfTakePhoto() {
        show()

        val take = rule.onNodeWithText(str(R.string.btn_photos_take)).fetchSemanticsNode().boundsInRoot
        val send = rule.onNodeWithText(str(R.string.btn_photos_send)).fetchSemanticsNode().boundsInRoot

        assertTrue(send.left >= take.right)
    }

    @Test
    fun firstPhoto_hasOnlyTheNextArrow() {
        show(count = 3, initialPage = 0)

        previousArrow().assertDoesNotExist()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun middlePhoto_hasBothArrows() {
        show(count = 3, initialPage = 1)

        previousArrow().assertIsDisplayed()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun lastPhoto_hasOnlyThePreviousArrow() {
        show(count = 3, initialPage = 2)

        previousArrow().assertIsDisplayed()
        nextArrow().assertDoesNotExist()
    }

    @Test
    fun singlePhoto_hasNoArrows() {
        show(count = 1)

        previousArrow().assertDoesNotExist()
        nextArrow().assertDoesNotExist()
    }

    @Test
    fun nextArrow_scrollsToTheFollowingPhoto() {
        show(count = 3, initialPage = 0)

        nextArrow().performClick()
        rule.waitForIdle()

        assertEquals(1, pager.currentPage)
        previousArrow().assertIsDisplayed()
    }

    @Test
    fun previousArrow_scrollsToThePrecedingPhoto() {
        show(count = 3, initialPage = 2)

        previousArrow().performClick()
        rule.waitForIdle()

        assertEquals(1, pager.currentPage)
    }

    @Test
    fun arrows_walkThroughAllPhotosAndBack() {
        show(count = 3)

        nextArrow().performClick()
        rule.waitForIdle()
        nextArrow().performClick()
        rule.waitForIdle()
        assertEquals(2, pager.currentPage)
        nextArrow().assertDoesNotExist()

        previousArrow().performClick()
        rule.waitForIdle()
        previousArrow().performClick()
        rule.waitForIdle()
        assertEquals(0, pager.currentPage)
        previousArrow().assertDoesNotExist()
    }

    @Test
    fun swipingLeft_showsNextPhoto() {
        show(count = 3, initialPage = 0)

        rule.onAllNodes(photoImage).onFirst().performTouchInput { swipeLeft() }
        rule.waitForIdle()

        assertEquals(1, pager.currentPage)
    }

    @Test
    fun swipingRight_showsPreviousPhoto() {
        show(count = 3, initialPage = 2)

        rule.onAllNodes(photoImage).onFirst().performTouchInput { swipeRight() }
        rule.waitForIdle()

        assertEquals(1, pager.currentPage)
    }

    @Test
    fun swipingRightOnFirstPhoto_staysOnFirstPhoto() {
        show(count = 3, initialPage = 0)

        rule.onAllNodes(photoImage).onFirst().performTouchInput { swipeRight() }
        rule.waitForIdle()

        assertEquals(0, pager.currentPage)
    }

    @Test
    fun clickingPhoto_invokesOnPhotoClick() {
        show()

        rule.onAllNodes(photoImage).onFirst().performClick()

        assertEquals(1, photoClicks)
        assertEquals(0, sendPhotoClicks)
    }

    @Test
    fun sendPhotoButton_invokesOnSendPhotoClick() {
        show()

        rule.onNodeWithText(str(R.string.btn_photos_send)).performClick()

        assertEquals(1, sendPhotoClicks)
        assertEquals(0, photoClicks)
    }

    @Test
    fun takePhotoButton_invokesOnTakePhotoClick() {
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
    }

    @Test
    fun backButton_invokesOnBackClick() {
        show()

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
    }
}
