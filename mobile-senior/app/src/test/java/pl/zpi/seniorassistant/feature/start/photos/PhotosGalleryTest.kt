package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class PhotosGalleryTest : ScreenTestBase() {

    private var backClicks = 0
    private var takePhotoClicks = 0

    private fun show(count: Int = 3) = setScreen {
        PhotosGallery(
            photos = testPhotos(count),
            onBackClick = { backClicks++ },
            onTakePhotoClick = { takePhotoClicks++ }
        )
    }

    private fun assertViewer() {
        rule.onNodeWithText(str(R.string.photos_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_all)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_return)).assertDoesNotExist()
    }

    private fun assertGrid() {
        rule.onNodeWithText(str(R.string.photos_all_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.photos_title)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_photos_return)).assertDoesNotExist()
    }

    private fun assertFullscreen() {
        rule.onNodeWithText(str(R.string.btn_photos_return)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.photos_title)).assertDoesNotExist()
    }

    private fun pressSystemBack() {
        // Klik tylko zleca rekompozycję, a BackHandler włącza się dopiero po niej, więc najpierw czekamy
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun openGrid() = rule.onNodeWithText(str(R.string.btn_photos_all)).performClick()
    private fun openFullscreen() = rule.onAllNodes(photoImage).onFirst().performClick()
    private fun nextArrow() = rule.onNodeWithContentDescription(str(R.string.btn_photos_next))
    private fun previousArrow() = rule.onNodeWithContentDescription(str(R.string.btn_photos_previous))

    @Test
    fun startsInViewerOnTheFirstPhoto() {
        show()

        assertViewer()
        previousArrow().assertDoesNotExist()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun showAllButton_opensGrid() {
        show()

        openGrid()

        assertGrid()
    }

    @Test
    fun gridBackButton_returnsToViewer() {
        show()
        openGrid()

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertViewer()
        assertEquals(0, backClicks)
    }

    @Test
    fun gridSystemBack_returnsToViewerInsteadOfLeavingTheScreen() {
        show()
        openGrid()

        pressSystemBack()

        assertViewer()
        assertEquals(0, backClicks)
    }

    @Test
    fun clickingGridCell_opensViewerOnThatPhoto() {
        show(count = 3)
        openGrid()

        rule.onAllNodes(photoImage)[2].performClick()
        rule.waitForIdle()

        assertViewer()
        previousArrow().assertIsDisplayed()
        nextArrow().assertDoesNotExist()
    }

    @Test
    fun clickingSecondGridCell_opensViewerInTheMiddle() {
        show(count = 3)
        openGrid()

        rule.onAllNodes(photoImage)[1].performClick()
        rule.waitForIdle()

        previousArrow().assertIsDisplayed()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun clickingFirstGridCell_opensViewerOnFirstPhoto() {
        show(count = 3)
        nextArrow().performClick()
        rule.waitForIdle()
        openGrid()

        rule.onAllNodes(photoImage)[0].performClick()
        rule.waitForIdle()

        previousArrow().assertDoesNotExist()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun clickingPhoto_opensFullscreen() {
        show()

        openFullscreen()

        assertFullscreen()
    }

    @Test
    fun fullscreenReturnButton_returnsToViewer() {
        show()
        openFullscreen()

        rule.onNodeWithText(str(R.string.btn_photos_return)).performClick()

        assertViewer()
        assertEquals(0, backClicks)
    }

    @Test
    fun fullscreenSystemBack_returnsToViewer() {
        show()
        openFullscreen()

        pressSystemBack()

        assertViewer()
        assertEquals(0, backClicks)
    }

    @Test
    fun currentPhotoSurvivesFullscreenRoundTrip() {
        show(count = 3)
        nextArrow().performClick()
        rule.waitForIdle()

        openFullscreen()
        rule.onNodeWithText(str(R.string.btn_photos_return)).performClick()
        rule.waitForIdle()

        previousArrow().assertIsDisplayed()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun currentPhotoSurvivesGridRoundTrip() {
        show(count = 3)
        nextArrow().performClick()
        rule.waitForIdle()

        openGrid()
        rule.onNodeWithText(str(R.string.btn_back)).performClick()
        rule.waitForIdle()

        previousArrow().assertIsDisplayed()
        nextArrow().assertIsDisplayed()
    }

    @Test
    fun viewerBackButton_leavesTheGallery() {
        show()

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun takePhoto_isAvailableInViewerAndInGrid() {
        show()

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()
        assertEquals(1, takePhotoClicks)

        openGrid()
        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()
        assertEquals(2, takePhotoClicks)
    }

    @Test
    fun takePhoto_isNotAvailableInFullscreen() {
        show()

        openFullscreen()

        rule.onNodeWithText(str(R.string.btn_photos_take)).assertDoesNotExist()
    }

    @Test
    fun singlePhotoLibrary_navigatesBetweenAllModes() {
        show(count = 1)

        assertViewer()
        openGrid()
        assertGrid()
        rule.onAllNodes(photoImage)[0].performClick()
        rule.waitForIdle()
        assertViewer()
        openFullscreen()
        assertFullscreen()
    }

    @Test
    fun gridMode_survivesActivityRecreation() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            PhotosGallery(photos = testPhotos(3), onBackClick = {}, onTakePhotoClick = {})
        }
        openGrid()
        assertGrid()

        restoration.emulateSavedInstanceStateRestore()

        assertGrid()
    }

    @Test
    fun fullscreenMode_andCurrentPhoto_surviveActivityRecreation() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            PhotosGallery(photos = testPhotos(3), onBackClick = {}, onTakePhotoClick = {})
        }
        nextArrow().performClick()
        rule.waitForIdle()
        openFullscreen()
        assertFullscreen()

        restoration.emulateSavedInstanceStateRestore()
        assertFullscreen()

        rule.onNodeWithText(str(R.string.btn_photos_return)).performClick()
        rule.waitForIdle()
        previousArrow().assertIsDisplayed()
        nextArrow().assertIsDisplayed()
    }
}
