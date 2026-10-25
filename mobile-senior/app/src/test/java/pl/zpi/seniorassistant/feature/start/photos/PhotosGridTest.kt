package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class PhotosGridTest : ScreenTestBase() {

    private var backClicks = 0
    private var takePhotoClicks = 0
    private val clickedIndexes = mutableListOf<Int>()

    private fun show(count: Int) = setScreen {
        PhotosGrid(
            photos = testPhotos(count),
            onBackClick = { backClicks++ },
            onPhotoClick = { clickedIndexes += it },
            onTakePhotoClick = { takePhotoClicks++ }
        )
    }

    @Test
    fun showsAllPhotosTitleBackAndTakePhotoButtons() {
        show(count = 8)

        rule.onNodeWithText(str(R.string.photos_all_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_take)).assertIsDisplayed()
    }

    @Test
    fun showsExactlyFourPhotosInTwoColumnsAndTwoRows() {
        show(count = 8)

        val cells = rule.onAllNodes(photoImage)
        val total = cells.fetchSemanticsNodes().size
        assertTrue("Siatka powinna mieć co najmniej 4 kafelki, ma $total", total >= 4)

        (0 until 4).forEach { cells[it].assertIsDisplayed() }
        (4 until total).forEach { cells[it].assertIsNotDisplayed() }

        val bounds = (0 until 4).map { cells[it].fetchSemanticsNode().boundsInRoot }
        assertEquals(bounds[0].top, bounds[1].top, 0.5f)
        assertTrue(bounds[1].left > bounds[0].left)
        assertEquals(bounds[0].left, bounds[2].left, 0.5f)
        assertEquals(bounds[1].left, bounds[3].left, 0.5f)
        assertTrue(bounds[2].top > bounds[0].top)
        assertEquals(bounds[2].top, bounds[3].top, 0.5f)
    }

    @Test
    fun cellsHaveEqualSize() {
        show(count = 8)

        val cells = rule.onAllNodes(photoImage)
        val sizes = (0 until 4).map { cells[it].fetchSemanticsNode().size }

        assertEquals(1, sizes.map { it.height }.distinct().size)
        val widths = sizes.map { it.width }
        assertTrue(widths.max() - widths.min() <= 1)
    }

    @Test
    fun fewerThanFourPhotos_showsOnlyTheAvailableOnes() {
        show(count = 1)

        rule.onAllNodes(photoImage).assertCountEquals(1)
    }

    @Test
    fun noPhotos_showsNoCellsButKeepsControls() {
        show(count = 0)

        rule.onAllNodes(photoImage).assertCountEquals(0)
        rule.onNodeWithText(str(R.string.btn_photos_take)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
    }

    @Test
    fun clickingACell_reportsItsIndex() {
        show(count = 8)

        rule.onAllNodes(photoImage)[2].performClick()

        assertEquals(listOf(2), clickedIndexes)
    }

    @Test
    fun clickingFirstCell_reportsIndexZero() {
        show(count = 8)

        rule.onAllNodes(photoImage)[0].performClick()

        assertEquals(listOf(0), clickedIndexes)
    }

    @Test
    fun afterScrolling_clickingLastVisibleCell_reportsTheLastIndex() {
        show(count = 8)

        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(7)
        rule.waitForIdle()
        rule.onAllNodes(photoImage).onLast().performClick()

        assertEquals(listOf(7), clickedIndexes)
    }

    @Test
    fun backButton_invokesOnBackClick() {
        show(count = 8)

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, backClicks)
        assertTrue(clickedIndexes.isEmpty())
    }

    @Test
    fun takePhotoButton_invokesOnTakePhotoClick() {
        show(count = 8)

        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, takePhotoClicks)
        assertTrue(clickedIndexes.isEmpty())
    }
}
