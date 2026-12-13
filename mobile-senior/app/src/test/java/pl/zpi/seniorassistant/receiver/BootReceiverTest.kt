package pl.zpi.seniorassistant.core.notifications

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkRequest
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.core.sync.SyncWorker
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BootReceiverTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val workManager = mockk<WorkManager>(relaxed = true)

    @Before
    fun setUp() {
        mockkStatic(WorkManager::class)
        every { WorkManager.getInstance(any()) } returns workManager
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun receiveAndCaptureWork(action: String): WorkRequest {
        val request = slot<WorkRequest>()
        every { workManager.enqueue(capture(request)) } returns mockk(relaxed = true)

        BootReceiver().onReceive(context, Intent(action))

        verify(exactly = 1) { workManager.enqueue(any<WorkRequest>()) }
        return request.captured
    }

    @Test
    fun afterPhoneRestart_remindersAreSyncedSoAlarmsAreScheduledAgain() {
        val work = receiveAndCaptureWork(Intent.ACTION_BOOT_COMPLETED)

        assertTrue(work is OneTimeWorkRequest)
        assertTrue(SyncWorker::class.java.name in work.tags)
    }

    @Test
    fun afterAppUpdate_remindersAreSyncedAgain() {
        val work = receiveAndCaptureWork(Intent.ACTION_MY_PACKAGE_REPLACED)

        assertTrue(SyncWorker::class.java.name in work.tags)
    }

    @Test
    fun manifest_registersReceiverForBootAndAppUpdate() {
        val manifest = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
            .map(::File)
            .first { it.exists() }
            .readText()
        val receiver = Regex("<receiver[^>]*BootReceiver.*?</receiver>", RegexOption.DOT_MATCHES_ALL)
            .find(manifest)?.value

        assertNotNull("BootReceiver brakuje w manifeście", receiver)
        assertTrue(receiver!!.contains("android.intent.action.BOOT_COMPLETED"))
        assertTrue(receiver.contains("android.intent.action.MY_PACKAGE_REPLACED"))
        assertTrue(manifest.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
    }
}
