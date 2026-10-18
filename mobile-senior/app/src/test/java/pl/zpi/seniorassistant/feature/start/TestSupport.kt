package pl.zpi.seniorassistant.feature.start

import android.app.Activity
import android.app.role.RoleManager
import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Bundle
import android.telephony.SmsManager
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.app.ActivityOptionsCompat
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.data.model.SeniorContact

class TestActivityResultRegistry : ActivityResultRegistry() {
    val launchedInputs = mutableListOf<Any?>()
    var permissionGranted: (String) -> Boolean = { true }
    var activityResult: (Intent) -> ActivityResult = { ActivityResult(Activity.RESULT_CANCELED, null) }
    var onLaunchHook: (Any?) -> Unit = {}

    val permissionRequests: List<String> get() = launchedInputs.filterIsInstance<String>()
    val multiPermissionRequests: List<List<String>>
        get() = launchedInputs.filterIsInstance<Array<*>>().map { arr -> arr.map { it as String } }
    val intentRequests: List<Intent> get() = launchedInputs.filterIsInstance<Intent>()

    @Suppress("UNCHECKED_CAST")
    override fun <I : Any?, O : Any?> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?
    ) {
        launchedInputs += input
        onLaunchHook(input)
        when (contract) {
            is ActivityResultContracts.RequestPermission ->
                dispatchResult(requestCode, permissionGranted(input as String))
            is ActivityResultContracts.RequestMultiplePermissions ->
                dispatchResult(
                    requestCode,
                    (input as Array<String>).associateWith { permissionGranted(it) }
                )
            is ActivityResultContracts.StartActivityForResult ->
                dispatchResult(requestCode, activityResult(input as Intent))
            else -> Unit
        }
    }
}

class TestContext(base: Context) : ContextWrapper(base) {
    val granted = mutableSetOf<String>()
    val startedIntents = mutableListOf<Intent>()
    val observers = mutableListOf<ContentObserver>()
    var roleManager: RoleManager? = null
    val smsManager: SmsManager = mockk(relaxed = true)
    val resolver: ContentResolver = mockk(relaxed = true) {
        every { registerContentObserver(any(), any(), any()) } answers {
            observers += thirdArg<ContentObserver>()
        }
    }

    override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
        if (permission in granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED

    override fun checkSelfPermission(permission: String): Int =
        if (permission in granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED

    override fun startActivity(intent: Intent) {
        startedIntents += intent
    }

    override fun startActivity(intent: Intent, options: Bundle?) {
        startedIntents += intent
    }

    override fun getContentResolver(): ContentResolver = resolver

    override fun getSystemServiceName(serviceClass: Class<*>): String? =
        if (serviceClass == SmsManager::class.java) SMS_SERVICE_NAME else super.getSystemServiceName(serviceClass)

    override fun getSystemService(name: String): Any? = when (name) {
        SMS_SERVICE_NAME -> smsManager
        ROLE_SERVICE -> roleManager
        else -> super.getSystemService(name)
    }

    private companion object {
        const val SMS_SERVICE_NAME = "test_sms_manager"
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h1200dp")
abstract class ScreenTestBase {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    lateinit var ctx: TestContext
    val registry = TestActivityResultRegistry()

    @Before
    fun baseSetUp() {
        ctx = TestContext(rule.activity)
    }

    @After
    fun baseTearDown() {
        unmockkAll()
    }

    fun setScreen(content: @Composable () -> Unit) {
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = registry
        }
        rule.setContent {
            CompositionLocalProvider(
                LocalContext provides ctx,
                LocalActivityResultRegistryOwner provides owner
            ) { content() }
        }
    }

    fun str(id: Int, vararg args: Any): String = ctx.getString(id, *args)

    fun clickText(text: String) {
        val scrollables = rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
        if (scrollables.isNotEmpty()) {
            try {
                rule.onNode(hasScrollAction()).performScrollToNode(hasText(text))
            } catch (_: AssertionError) {
            }
        }
        rule.onNodeWithText(text).performClick()
    }

    fun assertTextDisplayed(text: String): SemanticsNodeInteraction =
        rule.onNodeWithText(text).also { it.assertExists() }
}

fun contact(
    id: Number,
    name: String,
    favorite: Boolean = false,
    number: String = "50000000${id.toLong()}",
    photo: String? = null
) = SeniorContact(id = id.toLong(), name = name, number = number, isFavorite = favorite, photoUri = photo)
