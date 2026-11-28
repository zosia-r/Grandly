package pl.zpi.seniorassistant.feature.start

import androidx.compose.ui.test.assertIsDisplayed
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R

class StartScreenTest : ScreenTestBase() {

    private fun startViewModel(name: String? = null, standalone: Boolean = false) =
        mockk<StartViewModel>(relaxed = true) {
            every { seniorName } returns MutableStateFlow(name)
            every { this@mockk.standalone } returns MutableStateFlow(standalone)
        }

    @Test
    fun showsTitleAndAllActions() {
        setScreen {
            StartScreen(
                onCallClick = {},
                onSmsClick = {},
                onPhotosClick = {},
                onSosClick = {},
                onConnectCaregiverClick = {},
                viewModel = startViewModel()
            )
        }

        rule.onNodeWithText(str(R.string.title_communication)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_call)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_sms)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_photos)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_sos)).assertIsDisplayed()
    }

    @Test
    fun clickingCards_invokesMatchingCallbacks() {
        var calls = 0
        var sms = 0
        var photos = 0
        var sos = 0
        setScreen {
            StartScreen(
                onCallClick = { calls++ },
                onSmsClick = { sms++ },
                onPhotosClick = { photos++ },
                onSosClick = { sos++ },
                onConnectCaregiverClick = {},
                viewModel = startViewModel()
            )
        }

        rule.onNodeWithText(str(R.string.btn_call)).performClick()
        assertEquals(listOf(1, 0, 0, 0), listOf(calls, sms, photos, sos))
        rule.onNodeWithText(str(R.string.btn_sms)).performClick()
        assertEquals(listOf(1, 1, 0, 0), listOf(calls, sms, photos, sos))
        rule.onNodeWithText(str(R.string.btn_photos)).performClick()
        assertEquals(listOf(1, 1, 1, 0), listOf(calls, sms, photos, sos))
        rule.onNodeWithText(str(R.string.btn_sos)).performClick()
        assertEquals(listOf(1, 1, 1, 1), listOf(calls, sms, photos, sos))
    }

    @Test
    fun supportsCustomModifier() {
        setScreen {
            StartScreen(
                onCallClick = {},
                onSmsClick = {},
                onPhotosClick = {},
                onSosClick = {},
                onConnectCaregiverClick = {},
                modifier = androidx.compose.ui.Modifier,
                viewModel = startViewModel()
            )
        }
        rule.onNodeWithText(str(R.string.title_communication)).assertIsDisplayed()
    }

    @Test
    fun standalone_hidesSos() {
        setScreen {
            StartScreen(
                onCallClick = {},
                onSmsClick = {},
                onPhotosClick = {},
                onSosClick = {},
                onConnectCaregiverClick = {},
                viewModel = startViewModel(standalone = true)
            )
        }

        rule.onNodeWithText(str(R.string.btn_photos)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_sos)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_connect_caregiver)).assertIsDisplayed()
    }
}
