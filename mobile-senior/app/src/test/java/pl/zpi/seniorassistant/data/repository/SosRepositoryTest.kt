package pl.zpi.seniorassistant.data.repository

import android.Manifest
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.feature.start.TestContext
import retrofit2.Response
import java.io.IOException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SosRepositoryTest {

    private val ctx = TestContext(ApplicationProvider.getApplicationContext())
    private val api = mockk<BackendApiService>()
    private val profile = mockk<SeniorProfileRepository>(relaxed = true)
    private val repository = SosRepository(api, ctx, profile)

    private fun caregiverPhone(value: String?) {
        every { profile.cachedCaregiverPhone() } returns value
    }

    @Test
    fun sendSos_backendAccepts_returnsTrue() = runTest {
        coEvery { api.sendSos() } returns Response.success(Unit)

        assertTrue(repository.sendSos())
    }

    @Test
    fun sendSos_backendRejects_returnsFalse() = runTest {
        coEvery { api.sendSos() } returns Response.error(500, "".toResponseBody())

        assertFalse(repository.sendSos())
    }

    @Test
    fun sendSos_networkError_returnsFalse() = runTest {
        coEvery { api.sendSos() } throws IOException("offline")

        assertFalse(repository.sendSos())
    }

    @Test
    fun sendSos_cancellation_isNotSwallowed() = runTest {
        coEvery { api.sendSos() } throws CancellationException("cancelled")

        val rethrown = try {
            repository.sendSos()
            false
        } catch (e: CancellationException) {
            true
        }

        assertTrue(rethrown)
    }

    @Test
    fun caregiverPhone_keepsOnlyDigitsAndPlus() {
        caregiverPhone("+48 500-100-200")

        assertEquals("+48500100200", repository.caregiverPhone())
    }

    @Test
    fun caregiverPhone_withoutDigits_isTreatedAsMissing() {
        caregiverPhone("brak")
        assertNull(repository.caregiverPhone())

        caregiverPhone("+")
        assertNull(repository.caregiverPhone())

        caregiverPhone(null)
        assertNull(repository.caregiverPhone())
    }

    @Test
    fun sendSms_withoutCaregiverPhone_sendsNothing() {
        caregiverPhone(null)
        ctx.granted += Manifest.permission.SEND_SMS

        assertFalse(repository.sendSms())
        verify(exactly = 0) { ctx.smsManager.sendTextMessage(any(), any(), any(), any(), any()) }
    }

    @Test
    fun sendSms_withoutPermission_sendsNothing() {
        caregiverPhone("500100200")

        assertFalse(repository.sendSms())
        verify(exactly = 0) { ctx.smsManager.sendTextMessage(any(), any(), any(), any(), any()) }
    }

    @Test
    fun sendSms_sendsHelpMessageWithSeniorNameAndSavesIt() {
        caregiverPhone("500 100 200")
        every { profile.cachedName() } returns "Halina"
        ctx.granted += Manifest.permission.SEND_SMS

        assertTrue(repository.sendSms())

        val expected = ctx.getString(R.string.sos_sms_text, "Halina")
        verify(exactly = 1) { ctx.smsManager.sendTextMessage("500100200", null, expected, null, null) }
        verify(exactly = 1) { ctx.resolver.insert(any(), any()) }
    }

    @Test
    fun sendSms_withoutSeniorName_usesDefaultName() {
        caregiverPhone("500100200")
        every { profile.cachedName() } returns null
        ctx.granted += Manifest.permission.SEND_SMS

        repository.sendSms()

        val expected = ctx.getString(R.string.sos_sms_text, ctx.getString(R.string.sos_sms_default_name))
        verify(exactly = 1) { ctx.smsManager.sendTextMessage("500100200", null, expected, null, null) }
    }

    @Test
    fun refreshCaregiverPhone_errorIsIgnored() = runTest {
        coEvery { profile.refreshName() } throws IOException("offline")

        repository.refreshCaregiverPhone()

        coVerify(exactly = 1) { profile.refreshName() }
    }

    @Test
    fun refreshCaregiverPhone_cancellation_isNotSwallowed() = runTest {
        coEvery { profile.refreshName() } throws CancellationException("cancelled")

        val rethrown = try {
            repository.refreshCaregiverPhone()
            false
        } catch (e: CancellationException) {
            true
        }

        assertTrue(rethrown)
    }
}
