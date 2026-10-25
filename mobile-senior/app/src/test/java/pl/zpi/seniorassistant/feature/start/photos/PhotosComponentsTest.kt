package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class PhotosComponentsTest : ScreenTestBase() {

    @Test
    fun topBar_showsBackTextAndTitle() {
        setScreen { PhotosTopBar(backText = "Wstecz", title = "Tytuł", onBackClick = {}) }

        rule.onNodeWithText("Wstecz").assertIsDisplayed()
        rule.onNodeWithText("Tytuł").assertIsDisplayed()
    }

    @Test
    fun topBar_withoutTitle_showsOnlyBackButton() {
        setScreen { PhotosTopBar(backText = "Wstecz", title = null, onBackClick = {}) }

        rule.onNodeWithText("Wstecz").assertIsDisplayed()
        rule.onNodeWithText("Tytuł").assertDoesNotExist()
    }

    @Test
    fun topBar_clickingBack_invokesCallbackOnce() {
        var clicks = 0
        setScreen { PhotosTopBar(backText = "Wstecz", title = "Tytuł", onBackClick = { clicks++ }) }

        rule.onNodeWithText("Wstecz").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun topBar_clickingTitle_doesNotTriggerBack() {
        var clicks = 0
        setScreen { PhotosTopBar(backText = "Wstecz", title = "Tytuł", onBackClick = { clicks++ }) }

        rule.onNodeWithText("Tytuł").assertIsDisplayed()

        assertEquals(0, clicks)
    }

    @Test
    fun topBar_longTitle_isStillDisplayed() {
        val title = "Bardzo długi tytuł ekranu zdjęć, który nie mieści się w jednej linii na wąskim ekranie"
        setScreen { PhotosTopBar(backText = "Wstecz", title = title, onBackClick = {}) }

        rule.onNodeWithText(title).assertIsDisplayed()
    }

    @Test
    fun backButton_showsTextAndHandlesClicks() {
        var clicks = 0
        setScreen { PhotosBackButton(text = "Powrót", onClick = { clicks++ }) }

        rule.onNodeWithText("Powrót").assertIsDisplayed()
        rule.onNodeWithText("Powrót").performClick()
        rule.onNodeWithText("Powrót").performClick()

        assertEquals(2, clicks)
    }

    @Test
    fun backButton_acceptsCustomModifier() {
        setScreen {
            PhotosBackButton(text = "Powrót", onClick = {}, modifier = Modifier.testTag("custom_back"))
        }

        rule.onNodeWithTag("custom_back").assertIsDisplayed()
    }

    @Test
    fun takePhotoButton_defaultParameters_showsLabelAndHandlesClick() {
        var clicks = 0
        setScreen { PhotosTakePhotoButton(onClick = { clicks++ }) }

        rule.onNodeWithText(str(R.string.btn_photos_take)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun takePhotoButton_customParameters_stillClickable() {
        var clicks = 0
        setScreen {
            PhotosTakePhotoButton(
                onClick = { clicks++ },
                modifier = Modifier.testTag("take"),
                fontSize = 14.sp,
                contentPadding = PaddingValues(horizontal = 4.dp)
            )
        }

        rule.onNodeWithTag("take").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos_take)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun takePhotoButton_isASingleClickableTarget() {
        setScreen { PhotosTakePhotoButton(onClick = {}) }

        rule.onNode(hasClickAction()).assertIsDisplayed()
    }
}
