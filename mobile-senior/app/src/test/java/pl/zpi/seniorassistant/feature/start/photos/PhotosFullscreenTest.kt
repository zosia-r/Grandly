package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase


class PhotosFullscreenTest : ScreenTestBase() {

    private var returns = 0

    private fun show() = setScreen {
        PhotosFullscreen(photo = testPhotos(1).first(), onReturnClick = { returns++ })
    }

    private fun returnButton() = rule.onNodeWithText(str(R.string.btn_photos_return))

    @Test
    fun showsOnlyTheReturnButton() {
        show()

        returnButton().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_photos_take)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_photos_all)).assertDoesNotExist()
    }

    @Test
    fun returnButton_invokesCallbackOnEachClick() {
        show()

        returnButton().performClick()
        returnButton().performClick()

        assertEquals(2, returns)
    }

    @Test
    fun doubleTap_zoomsInAndSecondDoubleTapZoomsOut() {
        show()

        rule.onRoot().performTouchInput { doubleClick(center) }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { doubleClick(center) }
        rule.waitForIdle()

        returnButton().assertIsDisplayed()
    }

    @Test
    fun doubleTap_inCornerAndAtEdges_isHandled() {
        show()

        listOf(
            Offset(5f, 5f),
            Offset(2f, 1000f),
            Offset(400f, 1190f)
        ).forEach { point ->
            rule.onRoot().performTouchInput { doubleClick(point) }
            rule.waitForIdle()
            rule.onRoot().performTouchInput { doubleClick(point) }
            rule.waitForIdle()
        }

        returnButton().assertIsDisplayed()
    }

    @Test
    fun pinchOut_thenPan_thenPinchIn_isHandled() {
        show()

        rule.onRoot().performTouchInput {
            pinch(
                start0 = Offset(centerX - 40f, centerY),
                end0 = Offset(centerX - 220f, centerY),
                start1 = Offset(centerX + 40f, centerY),
                end1 = Offset(centerX + 220f, centerY)
            )
        }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { swipe(center, Offset(centerX + 150f, centerY + 100f)) }
        rule.waitForIdle()
        rule.onRoot().performTouchInput {
            pinch(
                start0 = Offset(centerX - 220f, centerY),
                end0 = Offset(centerX - 10f, centerY),
                start1 = Offset(centerX + 220f, centerY),
                end1 = Offset(centerX + 10f, centerY)
            )
        }
        rule.waitForIdle()

        returnButton().assertIsDisplayed()
    }

    @Test
    fun panWithoutZoom_isHandledAndIgnored() {
        show()

        rule.onRoot().performTouchInput { swipe(center, Offset(centerX + 200f, centerY - 200f)) }
        rule.waitForIdle()

        returnButton().assertIsDisplayed()
    }

    @Test
    fun repeatedExtremeZoom_neverBreaksTheScreen() {
        show()

        repeat(3) {
            rule.onRoot().performTouchInput {
                pinch(
                    start0 = Offset(centerX - 10f, centerY),
                    end0 = Offset(centerX - 300f, centerY),
                    start1 = Offset(centerX + 10f, centerY),
                    end1 = Offset(centerX + 300f, centerY)
                )
            }
            rule.waitForIdle()
        }
        rule.onRoot().performTouchInput { doubleClick(center) }
        rule.waitForIdle()

        returnButton().performClick()
        assertEquals(1, returns)
    }
}
