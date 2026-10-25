package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotosZoomMathTest {

    private val screen = IntSize(1000, 2000)
    private val delta = 0.001f

    private fun assertOffset(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, delta)
        assertEquals(expected.y, actual.y, delta)
    }

    @Test
    fun constants_haveSensibleRelation() {
        assertEquals(5f, MAX_ZOOM, delta)
        assertEquals(2.5f, DOUBLE_TAP_ZOOM, delta)
        assertTrue(DOUBLE_TAP_ZOOM > 1f && DOUBLE_TAP_ZOOM <= MAX_ZOOM)
    }

    @Test
    fun maxOffset_atNoZoom_isZero() {
        assertOffset(Offset.Zero, maxOffset(screen, 1f))
    }

    @Test
    fun maxOffset_isHalfOfTheOverflowOnEachAxis() {
        assertOffset(Offset(1000f, 2000f), maxOffset(screen, 3f))
        assertOffset(Offset(750f, 1500f), maxOffset(screen, 2.5f))
        assertOffset(Offset(2000f, 4000f), maxOffset(screen, 5f))
    }

    @Test
    fun maxOffset_emptyContainer_isZero() {
        assertOffset(Offset.Zero, maxOffset(IntSize.Zero, 5f))
    }

    @Test
    fun coerceWithin_valueInsideRange_isUnchanged() {
        assertOffset(Offset(100f, -200f), Offset(100f, -200f).coerceWithin(Offset(750f, 1500f)))
    }

    @Test
    fun coerceWithin_clipsEachAxisSeparately() {
        assertOffset(Offset(750f, 10f), Offset(900f, 10f).coerceWithin(Offset(750f, 1500f)))
        assertOffset(Offset(10f, -1500f), Offset(10f, -9999f).coerceWithin(Offset(750f, 1500f)))
        assertOffset(Offset(-750f, 1500f), Offset(-1000f, 2000f).coerceWithin(Offset(750f, 1500f)))
    }

    @Test
    fun coerceWithin_valueOnBoundary_isKept() {
        assertOffset(Offset(750f, -1500f), Offset(750f, -1500f).coerceWithin(Offset(750f, 1500f)))
    }

    @Test
    fun coerceWithin_zeroMax_forcesOffsetToZero() {
        assertOffset(Offset.Zero, Offset(300f, -400f).coerceWithin(Offset.Zero))
    }

    @Test
    fun doubleTapOffset_tapInCenter_doesNotMoveThePhoto() {
        assertOffset(Offset.Zero, doubleTapOffset(screen, Offset(500f, 1000f), DOUBLE_TAP_ZOOM))
    }

    @Test
    fun doubleTapOffset_tapRightOfCenter_shiftsPhotoLeft() {
        assertOffset(Offset(-300f, 0f), doubleTapOffset(screen, Offset(700f, 1000f), DOUBLE_TAP_ZOOM))
    }

    @Test
    fun doubleTapOffset_tapBelowCenter_shiftsPhotoUp() {
        assertOffset(Offset(0f, -600f), doubleTapOffset(screen, Offset(500f, 1400f), DOUBLE_TAP_ZOOM))
    }

    @Test
    fun doubleTapOffset_tapInCorner_isClampedToTheEdge() {
        assertOffset(Offset(750f, 1500f), doubleTapOffset(screen, Offset(0f, 0f), DOUBLE_TAP_ZOOM))
        assertOffset(Offset(-750f, -1500f), doubleTapOffset(screen, Offset(1000f, 2000f), DOUBLE_TAP_ZOOM))
    }

    @Test
    fun doubleTapOffset_tapOutsideTheScreen_isStillClamped() {
        assertOffset(Offset(750f, 1500f), doubleTapOffset(screen, Offset(-200f, -200f), DOUBLE_TAP_ZOOM))
    }

    @Test
    fun doubleTapOffset_keepsTappedPointUnderTheFinger() {
        val tap = Offset(620f, 1250f)
        val scale = DOUBLE_TAP_ZOOM
        val center = Offset(screen.width / 2f, screen.height / 2f)

        val offset = doubleTapOffset(screen, tap, scale)

        val onScreen = center + (tap - center) * scale + offset
        assertOffset(tap, onScreen)
    }

    @Test
    fun doubleTapOffset_noZoom_isZero() {
        assertOffset(Offset.Zero, doubleTapOffset(screen, Offset(123f, 456f), 1f))
    }

    @Test
    fun doubleTapOffset_emptyContainer_isZero() {
        assertOffset(Offset.Zero, doubleTapOffset(IntSize.Zero, Offset(10f, 10f), DOUBLE_TAP_ZOOM))
    }
}
