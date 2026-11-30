package pl.zpi.seniorassistant.feature.voice

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class VoiceReminderCardTest : ScreenTestBase() {

    private fun viewModel(isDue: Boolean) = mockk<VoiceReminderViewModel>(relaxed = true) {
        every { this@mockk.isDue } returns MutableStateFlow(isDue)
    }

    @Test
    fun dueReminder_showsTitleAndActionButton() {
        setScreen { VoiceReminderCard(onClick = {}, viewModel = viewModel(isDue = true)) }

        rule.onNodeWithText(str(R.string.voice_reminder_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.voice_reminder_action)).assertIsDisplayed()
    }

    @Test
    fun dueReminder_actionButtonOpensExercise() {
        var clicks = 0
        setScreen { VoiceReminderCard(onClick = { clicks++ }, viewModel = viewModel(isDue = true)) }

        rule.onNodeWithText(str(R.string.voice_reminder_action)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun dueReminder_titleClickAlsoOpensExercise() {
        var clicks = 0
        setScreen { VoiceReminderCard(onClick = { clicks++ }, viewModel = viewModel(isDue = true)) }

        rule.onNodeWithText(str(R.string.voice_reminder_title)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun dueReminder_isASingleClickableElementWithActionLabel() {
        setScreen { VoiceReminderCard(onClick = {}, viewModel = viewModel(isDue = true)) }

        rule.onAllNodes(hasClickAction()).assertCountEquals(1)
        rule.onNode(hasClickAction()).assert(
            SemanticsMatcher("has click label") {
                it.config.getOrNull(SemanticsActions.OnClick)?.label == str(R.string.voice_reminder_action)
            }
        )
    }

    @Test
    fun reminderNotDue_isNotShown() {
        setScreen { VoiceReminderCard(onClick = {}, viewModel = viewModel(isDue = false)) }

        rule.onNodeWithText(str(R.string.voice_reminder_title)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.voice_reminder_action)).assertDoesNotExist()
    }

    @Test
    fun reminder_refreshesStateWhenScreenResumes() {
        val vm = viewModel(isDue = true)

        setScreen { VoiceReminderCard(onClick = {}, viewModel = vm) }
        rule.waitForIdle()

        verify(atLeast = 1) { vm.refresh() }
    }
}
