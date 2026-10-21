package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.R

class CallConfirmationScreenTest : ScreenTestBase() {

    private fun viewModel(photo: String?) = mockk<CallConfirmationViewModel> {
        every { photoUri } returns MutableStateFlow(photo)
    }

    private fun show(
        name: String = "Anna Nowak",
        number: String = "500100200",
        photo: String? = null,
        onCancel: () -> Unit = {}
    ) = setScreen {
        CallConfirmationScreen(
            contactName = name,
            contactNumber = number,
            onCancelClick = onCancel,
            viewModel = viewModel(photo)
        )
    }

    @Test
    fun showsConfirmationTextAndName() {
        show()

        rule.onNodeWithText(str(R.string.call_confirm_message)).assertIsDisplayed()
        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_call)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_cancel)).assertIsDisplayed()
    }

    @Test
    fun withPhoto_rendersImageWithNameDescription() {
        show(photo = "file:///nonexistent/photo.jpg")

        rule.onNodeWithContentDescription("Anna Nowak").assertExists()
    }

    @Test
    fun withEmptyPhoto_hidesImage() {
        show(photo = "")

        rule.onNodeWithContentDescription("Anna Nowak").assertDoesNotExist()
    }

    @Test
    fun blankName_showsNumberInstead() {
        show(name = "  ", number = "500100200")

        rule.onNodeWithText("500100200").assertIsDisplayed()
    }

    @Test
    fun nullStringName_showsNumberInstead() {
        show(name = "null", number = "600700800")

        rule.onNodeWithText("600700800").assertIsDisplayed()
    }

    @Test
    fun callWithPermission_startsCallIntentWithoutAskingForPermission() {
        ctx.granted += Manifest.permission.CALL_PHONE
        show(number = "500100200")

        rule.onNodeWithText(str(R.string.btn_call)).performClick()

        assertTrue(registry.permissionRequests.isEmpty())
        assertEquals(1, ctx.startedIntents.size)
        assertEquals(Intent.ACTION_CALL, ctx.startedIntents[0].action)
        assertEquals("tel:500100200", ctx.startedIntents[0].dataString)
    }

    @Test
    fun callWithoutPermission_requestsItAndCallsWhenGranted() {
        registry.permissionGranted = { true }
        show(number = "500100200")

        rule.onNodeWithText(str(R.string.btn_call)).performClick()

        assertEquals(listOf(Manifest.permission.CALL_PHONE), registry.permissionRequests)
        assertEquals(1, ctx.startedIntents.size)
        assertEquals("tel:500100200", ctx.startedIntents[0].dataString)
    }

    @Test
    fun callWithoutPermission_doesNotCallWhenDenied() {
        registry.permissionGranted = { false }
        show()

        rule.onNodeWithText(str(R.string.btn_call)).performClick()

        assertEquals(listOf(Manifest.permission.CALL_PHONE), registry.permissionRequests)
        assertTrue(ctx.startedIntents.isEmpty())
    }

    @Test
    fun cancelButton_invokesCallback() {
        var cancelled = false
        show(onCancel = { cancelled = true })

        rule.onNodeWithText(str(R.string.btn_cancel)).performClick()

        assertTrue(cancelled)
    }

    @Test
    fun supportsCustomModifier() {
        setScreen {
            CallConfirmationScreen(
                contactName = "Anna",
                contactNumber = "123",
                onCancelClick = {},
                modifier = androidx.compose.ui.Modifier,
                viewModel = viewModel(null)
            )
        }
        rule.onNodeWithText(str(R.string.call_confirm_message)).assertIsDisplayed()
    }
}
