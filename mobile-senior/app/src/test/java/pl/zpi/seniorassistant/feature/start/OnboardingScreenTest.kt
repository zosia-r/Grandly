package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import androidx.activity.result.ActivityResult
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.R

class OnboardingScreenTest : ScreenTestBase() {

    private val roleIntent = Intent("test.REQUEST_ROLE")

    @Before
    fun requireTiramisu() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
    }

    private fun role(held: Boolean, available: Boolean = true) = mockk<RoleManager> {
        every { isRoleHeld(RoleManager.ROLE_SMS) } returns held
        every { isRoleAvailable(RoleManager.ROLE_SMS) } returns available
        every { createRequestRoleIntent(RoleManager.ROLE_SMS) } returns roleIntent
    }

    private fun grantAllPermissions() {
        ctx.granted += Manifest.permission.READ_CONTACTS
        ctx.granted += Manifest.permission.POST_NOTIFICATIONS
    }

    private fun show(onFinish: () -> Unit = {}) = setScreen { OnboardingScreen(onFinishOnboarding = onFinish) }

    private fun click(text: String) {
        rule.onNodeWithText(text).performScrollTo().performClick()
    }

    @Test
    fun showsInstructionsAndSteps() {
        show()

        rule.onNodeWithText(str(R.string.onboarding_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.onboarding_caregiver_hint)).assertExists()
        rule.onNodeWithText(str(R.string.onboarding_steps_title)).assertExists()
        rule.onNodeWithText(str(R.string.onboarding_steps_subtitle)).assertExists()
        rule.onNodeWithText(str(R.string.onboarding_step_1)).assertExists()
        rule.onNodeWithText(str(R.string.onboarding_step_2)).assertExists()
        rule.onNodeWithText(str(R.string.onboarding_step_3)).assertExists()
        listOf("1", "2", "3").forEach { rule.onNode(hasText(it)).assertExists() }
    }

    @Test
    fun notReady_showsSetupAndSkipButtons() {
        show()

        rule.onNodeWithText(str(R.string.btn_start_setup)).assertExists()
        rule.onNodeWithText(str(R.string.btn_skip_for_now)).assertExists()
        rule.onNodeWithText(str(R.string.onboarding_all_ready)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_go_to_app)).assertDoesNotExist()
    }

    @Test
    fun skipButton_finishesOnboarding() {
        var finished = 0
        show { finished++ }

        click(str(R.string.btn_skip_for_now))

        assertEquals(1, finished)
    }

    @Test
    fun allReady_showsReadyCardAndGoToAppButton() {
        ctx.roleManager = role(held = true)
        grantAllPermissions()
        var finished = 0
        show { finished++ }

        rule.onNodeWithText(str(R.string.onboarding_all_ready)).assertExists()
        rule.onNodeWithText(str(R.string.btn_start_setup)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_skip_for_now)).assertDoesNotExist()
        click(str(R.string.btn_go_to_app))

        assertEquals(1, finished)
    }

    @Test
    fun roleHeld_butPermissionsMissing_stillShowsSetup() {
        ctx.roleManager = role(held = true)
        show()

        rule.onNodeWithText(str(R.string.btn_start_setup)).assertExists()
    }

    @Test
    fun setup_whenNotDefault_requestsSmsRoleThenPermissions() {
        ctx.roleManager = role(held = false)
        registry.onLaunchHook = { input ->
            if (input is Array<*>) {
                ctx.granted += Manifest.permission.READ_CONTACTS
                ctx.granted += Manifest.permission.POST_NOTIFICATIONS
            }
        }
        registry.permissionGranted = { true }
        show()

        click(str(R.string.btn_start_setup))

        assertEquals(listOf(roleIntent), registry.intentRequests)
        assertEquals(
            listOf(listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS)),
            registry.multiPermissionRequests
        )
    }

    @Test
    fun setup_roleRequestCancelled_stillAsksForPermissions() {
        ctx.roleManager = role(held = false)
        registry.activityResult = { ActivityResult(android.app.Activity.RESULT_CANCELED, null) }
        show()

        click(str(R.string.btn_start_setup))

        assertEquals(1, registry.multiPermissionRequests.size)
        rule.onNodeWithText(str(R.string.btn_start_setup)).assertExists()
    }

    @Test
    fun setup_whenRoleUnavailable_launchesNothing() {
        ctx.roleManager = role(held = false, available = false)
        show()

        click(str(R.string.btn_start_setup))

        assertTrue(registry.launchedInputs.isEmpty())
    }

    @Test
    fun setup_whenNoRoleManager_launchesNothing() {
        ctx.roleManager = null
        show()

        click(str(R.string.btn_start_setup))

        assertTrue(registry.launchedInputs.isEmpty())
    }

    @Test
    fun setup_whenAlreadyDefault_requestsOnlyPermissions() {
        ctx.roleManager = role(held = true)
        show()

        click(str(R.string.btn_start_setup))

        assertTrue(registry.intentRequests.isEmpty())
        assertEquals(
            listOf(listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS)),
            registry.multiPermissionRequests
        )
    }

    @Test
    fun onlyContactsPermission_isNotEnoughOnTiramisuAndAbove() {
        ctx.roleManager = role(held = true)
        ctx.granted += Manifest.permission.READ_CONTACTS
        show()

        rule.onNodeWithText(str(R.string.btn_start_setup)).assertExists()
    }

    @Test
    fun resume_refreshesStateAfterUserGrantsEverything() {
        show()
        rule.onNodeWithText(str(R.string.btn_start_setup)).assertExists()

        ctx.roleManager = role(held = true)
        grantAllPermissions()
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()

        rule.onNodeWithText(str(R.string.onboarding_all_ready)).assertExists()
    }
}

@Config(sdk = [28], qualifiers = "w411dp-h1200dp")
class OnboardingLegacySdkTest : ScreenTestBase() {

    @Test
    fun setup_requestsChangeDefaultSmsIntentThenOnlyContactsPermission() {
        setScreen { OnboardingScreen(onFinishOnboarding = {}) }

        rule.onNodeWithText(str(R.string.btn_start_setup)).performScrollTo().performClick()

        assertEquals(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT, registry.intentRequests.single().action)
        assertEquals(
            ctx.packageName,
            registry.intentRequests.single().getStringExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME)
        )
        assertEquals(listOf(listOf(Manifest.permission.READ_CONTACTS)), registry.multiPermissionRequests)
    }

    @Test
    fun onlyContactsPermission_isEnoughBeforeTiramisu() {
        ctx.granted += Manifest.permission.READ_CONTACTS
        setScreen { OnboardingScreen(onFinishOnboarding = {}) }

        rule.onNodeWithText(str(R.string.btn_start_setup)).assertExists()
    }
}

@Config(sdk = [30], qualifiers = "w411dp-h1200dp")
class OnboardingSdk30Test : ScreenTestBase() {

    @Test
    fun onlyContactsPermission_isEnoughOnSdk30() {
        val role = mockk<RoleManager> {
            every { isRoleHeld(RoleManager.ROLE_SMS) } returns true
        }
        ctx.roleManager = role
        ctx.granted += Manifest.permission.READ_CONTACTS

        var finished = 0
        setScreen { OnboardingScreen(onFinishOnboarding = { finished++ }) }

        rule.onNodeWithText(str(R.string.onboarding_all_ready)).assertExists()
        rule.onNodeWithText(str(R.string.btn_go_to_app)).performClick()
        assertEquals(1, finished)
    }
}
