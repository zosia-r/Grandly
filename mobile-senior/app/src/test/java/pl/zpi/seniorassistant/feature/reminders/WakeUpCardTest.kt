package pl.zpi.seniorassistant.feature.reminders

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class WakeUpCardTest : ScreenTestBase() {

    @Test
    fun showsGreetingAndAction() {
        setScreen { WakeUpCard(isSending = false, onClick = {}) }

        rule.onNodeWithText(str(R.string.wake_up_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.wake_up_action)).assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun clickingAction_checksIn() {
        var clicks = 0
        setScreen { WakeUpCard(isSending = false, onClick = { clicks++ }) }

        rule.onNodeWithText(str(R.string.wake_up_action)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun whileSending_actionIsDisabled() {
        var clicks = 0
        setScreen { WakeUpCard(isSending = true, onClick = { clicks++ }) }

        rule.onNodeWithText(str(R.string.wake_up_action)).assertIsNotEnabled().performClick()

        assertEquals(0, clicks)
    }

    @Test
    fun card_isAnnouncedAsTheNextItem() {
        setScreen { WakeUpCard(isSending = false, onClick = {}) }

        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, str(R.string.reminder_next))
        ).assertExists()
    }
}
