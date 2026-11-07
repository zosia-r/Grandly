package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.notifications.SmsNotificationRouter

class DialpadScreenTest : ScreenTestBase() {

    @After
    fun clearRouter() {
        SmsNotificationRouter.pendingPhoneNumber.value = null
    }

    private fun show(
        isSmsMode: Boolean = false,
        onBack: () -> Unit = {},
        onSmsConfirmed: ((String) -> Unit)? = null
    ) = setScreen {
        DialpadScreen(
            onBackClick = onBack,
            isSmsMode = isSmsMode,
            onSmsNumberConfirmed = onSmsConfirmed
        )
    }

    private fun press(vararg keys: String) = keys.forEach {
        rule.onNode(hasText(it) and hasClickAction()).performClick()
    }

    private fun tapDelete() {
        rule.onNodeWithContentDescription(str(R.string.remove_digit)).performTouchInput {
            down(center)
            up()
        }
    }

    private val callAction get() = rule.onNode(hasText(str(R.string.btn_call)) and hasClickAction())
    private val smsAction get() = rule.onNode(hasText(str(R.string.title_send_sms)) and hasClickAction())

    @Test
    fun showsAllKeysTitleAndCallAction() {
        show()

        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").forEach {
            rule.onNode(hasText(it) and hasClickAction()).assertIsDisplayed()
        }
        rule.onNodeWithText(str(R.string.btn_enter_number)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
        callAction.assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.remove_digit)).assertDoesNotExist()
    }

    @Test
    fun smsMode_showsSendSmsAction() {
        show(isSmsMode = true)

        smsAction.assertIsDisplayed()
    }

    @Test
    fun typingKeys_buildsNumberAndShowsDeleteButton() {
        show()

        press("5", "0", "*", "#")

        rule.onNode(hasText("50*#") and !hasClickAction()).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.remove_digit)).assertIsDisplayed()
    }

    @Test
    fun tappingDelete_removesLastCharacter() {
        show()
        press("1", "2", "3")

        tapDelete()

        rule.onNode(hasText("12") and !hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun deletingLastCharacter_hidesDeleteButton() {
        show()
        press("7")

        tapDelete()

        rule.onNodeWithContentDescription(str(R.string.remove_digit)).assertDoesNotExist()
    }

    @Test
    fun longPressDelete_clearsWholeNumber() {
        show()
        press("1", "2", "3", "4")
        rule.mainClock.autoAdvance = false

        rule.onNodeWithContentDescription(str(R.string.remove_digit)).performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(3000)

        rule.onNodeWithContentDescription(str(R.string.remove_digit)).assertDoesNotExist()
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun callWithEmptyNumber_doesNothing() {
        show()

        callAction.performClick()

        assertTrue(ctx.startedIntents.isEmpty())
        assertTrue(registry.permissionRequests.isEmpty())
    }

    @Test
    fun callWithPermission_startsCallIntent() {
        ctx.granted += Manifest.permission.CALL_PHONE
        show()
        press("1", "2", "3")

        callAction.performClick()

        assertTrue(registry.permissionRequests.isEmpty())
        assertEquals(1, ctx.startedIntents.size)
        assertEquals(Intent.ACTION_CALL, ctx.startedIntents[0].action)
        assertEquals("tel:123", ctx.startedIntents[0].dataString)
    }

    @Test
    fun callWithoutPermission_requestsItAndCallsWhenGranted() {
        registry.permissionGranted = { true }
        show()
        press("9", "9")

        callAction.performClick()

        assertEquals(listOf(Manifest.permission.CALL_PHONE), registry.permissionRequests)
        assertEquals("tel:99", ctx.startedIntents.single().dataString)
    }

    @Test
    fun callWithoutPermission_doesNotCallWhenDenied() {
        registry.permissionGranted = { false }
        show()
        press("9")

        callAction.performClick()

        assertEquals(listOf(Manifest.permission.CALL_PHONE), registry.permissionRequests)
        assertTrue(ctx.startedIntents.isEmpty())
    }

    @Test
    fun smsMode_withConfirmCallback_passesNumber() {
        var confirmed: String? = null
        var back = 0
        show(isSmsMode = true, onBack = { back++ }, onSmsConfirmed = { confirmed = it })
        press("5", "5")

        smsAction.performClick()

        assertEquals("55", confirmed)
        assertEquals(0, back)
        assertNull(SmsNotificationRouter.pendingPhoneNumber.value)
    }

    @Test
    fun smsMode_withoutCallback_setsPendingNumberAndGoesBack() {
        var back = 0
        show(isSmsMode = true, onBack = { back++ })
        press("4", "2")

        smsAction.performClick()

        assertEquals("42", SmsNotificationRouter.pendingPhoneNumber.value)
        assertEquals(1, back)
        assertTrue(ctx.startedIntents.isEmpty())
    }

    @Test
    fun smsMode_emptyNumber_doesNothing() {
        var back = 0
        show(isSmsMode = true, onBack = { back++ })

        smsAction.performClick()

        assertEquals(0, back)
        assertNull(SmsNotificationRouter.pendingPhoneNumber.value)
    }

    @Test
    fun backButton_invokesCallback() {
        var back = 0
        show(onBack = { back++ })

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, back)
    }

    @Test
    fun supportsCustomModifier() {
        setScreen {
            DialpadScreen(
                onBackClick = {},
                modifier = androidx.compose.ui.Modifier
            )
        }
        rule.onNodeWithText(str(R.string.btn_enter_number)).assertIsDisplayed()
    }
}
