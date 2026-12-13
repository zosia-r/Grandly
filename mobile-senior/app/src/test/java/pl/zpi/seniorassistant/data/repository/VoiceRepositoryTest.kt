package pl.zpi.seniorassistant.data.repository

import pl.zpi.seniorassistant.data.mapper.toModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import pl.zpi.seniorassistant.data.network.BackendApiService
import pl.zpi.seniorassistant.data.network.VoiceAvailabilityDto
import pl.zpi.seniorassistant.data.network.VoiceConsentRequestDto
import pl.zpi.seniorassistant.data.network.VoiceConsentStatusDto
import pl.zpi.seniorassistant.data.network.VoiceRecordingDto
import pl.zpi.seniorassistant.data.network.VoiceSessionDto
import pl.zpi.seniorassistant.data.network.VoiceVariantDto
import retrofit2.Response
import java.io.IOException

class VoiceRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val api = mockk<BackendApiService>()
    private val repository = VoiceRepository(api)

    private fun <T> error(code: Int): Response<T> = Response.error(code, "".toResponseBody())

    private fun RequestBody.readText(): String {
        val buffer = Buffer()
        writeTo(buffer)
        return buffer.readUtf8()
    }

    private val session = VoiceSessionDto(id = "s1", status = "CREATED", recordings = emptyList())

    private val recordingDto = VoiceRecordingDto(
        id = "r1",
        variant = VoiceVariantDto("v1", "SFT", "SFT_ANIMALS", "Polecenie", emptyMap())
    )

    private fun stubUpload(response: Response<VoiceRecordingDto>) {
        coEvery { api.uploadVoiceRecording(any(), any(), any(), any(), any()) } returns response
    }

    private suspend fun upload(
        qualityStatus: String = "OK",
        qualityReason: String? = null
    ): VoiceUploadResult {
        val file = folder.newFile().also { it.writeBytes(ByteArray(100)) }
        return repository.uploadRecording("s1", "r1", file, qualityStatus, qualityReason)
    }

    @Test
    fun startSession_returnsSessionOnSuccess() = runTest {
        coEvery { api.startVoiceSession() } returns Response.success(session)

        assertEquals(session.toModel(), repository.startSession())
    }

    @Test
    fun startSession_returnsNullOnHttpError() = runTest {
        coEvery { api.startVoiceSession() } returns error(409)

        assertNull(repository.startSession())
    }

    @Test
    fun startSession_returnsNullOnNetworkException() = runTest {
        coEvery { api.startVoiceSession() } throws IOException("brak sieci")

        assertNull(repository.startSession())
    }

    @Test
    fun uploadRecording_successGivesSuccess() = runTest {
        stubUpload(Response.success(recordingDto))

        assertEquals(VoiceUploadResult.SUCCESS, upload())
    }

    @Test
    fun uploadRecording_permanentErrorsAreRejected() = runTest {
        for (code in listOf(404, 409, 422)) {
            stubUpload(error(code))

            assertEquals("kod $code", VoiceUploadResult.REJECTED, upload())
        }
    }

    @Test
    fun uploadRecording_serverAndAuthErrorsAreRetried() = runTest {
        for (code in listOf(401, 408, 429, 500, 503)) {
            stubUpload(error(code))

            assertEquals("kod $code", VoiceUploadResult.RETRY, upload())
        }
    }

    @Test
    fun uploadRecording_networkExceptionIsRetried() = runTest {
        coEvery { api.uploadVoiceRecording(any(), any(), any(), any(), any()) } throws IOException("brak sieci")

        assertEquals(VoiceUploadResult.RETRY, upload())
    }

    @Test
    fun uploadRecording_sendsIdsAndQualityFields() = runTest {
        val sessionId = slot<String>()
        val recordingId = slot<String>()
        val filePart = slot<MultipartBody.Part>()
        val status = slot<RequestBody>()
        val reason = slot<RequestBody?>()
        coEvery {
            api.uploadVoiceRecording(capture(sessionId), capture(recordingId), capture(filePart), capture(status), captureNullable(reason))
        } returns Response.success(recordingDto)

        upload(qualityStatus = "BAD", qualityReason = "za cicho")

        assertEquals("s1", sessionId.captured)
        assertEquals("r1", recordingId.captured)
        assertNotNull(filePart.captured)
        assertEquals("BAD", status.captured.readText())
        assertEquals("za cicho", reason.captured?.readText())
    }

    @Test
    fun uploadRecording_withoutReasonSendsNull() = runTest {
        val reason = slot<RequestBody?>()
        coEvery {
            api.uploadVoiceRecording(any(), any(), any(), any(), captureNullable(reason))
        } returns Response.success(recordingDto)

        upload()

        assertNull(reason.captured)
    }

    @Test
    fun completeSession_isTrueOnSuccess() = runTest {
        coEvery { api.completeVoiceSession("s1") } returns Response.success(session)

        assertTrue(repository.completeSession("s1"))
    }

    @Test
    fun completeSession_isFalseOnHttpErrorAndException() = runTest {
        coEvery { api.completeVoiceSession("s1") } returns error(409)
        assertFalse(repository.completeSession("s1"))

        coEvery { api.completeVoiceSession("s1") } throws IOException("brak sieci")
        assertFalse(repository.completeSession("s1"))
    }

    @Test
    fun getAvailability_returnsBodyOnSuccess() = runTest {
        val availability = VoiceAvailabilityDto(true, null, "2026-11-21T10:00:00+01:00", null)
        coEvery { api.getVoiceAvailability() } returns Response.success(availability)

        assertEquals(availability.toModel(), repository.getAvailability())
    }

    @Test
    fun getAvailability_returnsNullWhenEndpointMissingOrFailing() = runTest {
        coEvery { api.getVoiceAvailability() } returns error(404)
        assertNull(repository.getAvailability())

        coEvery { api.getVoiceAvailability() } throws IOException("brak sieci")
        assertNull(repository.getAvailability())
    }

    @Test
    fun getConsentState_mapsKnownStates() = runTest {
        for (state in VoiceConsentState.values()) {
            coEvery { api.getVoiceConsent() } returns VoiceConsentStatusDto(state.name)

            assertEquals(state, repository.getConsentState())
        }
    }

    @Test
    fun getConsentState_unknownStateOrFailureGivesNull() = runTest {
        coEvery { api.getVoiceConsent() } returns VoiceConsentStatusDto("COS_NOWEGO")
        assertNull(repository.getConsentState())

        coEvery { api.getVoiceConsent() } throws IOException("brak sieci")
        assertNull(repository.getConsentState())
    }

    @Test
    fun grantConsent_sendsCurrentTextVersion() = runTest {
        val body = slot<VoiceConsentRequestDto>()
        coEvery { api.grantVoiceConsent(capture(body)) } returns Response.success(Unit)

        assertTrue(repository.grantConsent())
        assertEquals(VOICE_CONSENT_TEXT_VERSION, body.captured.consentTextVersion)
    }

    @Test
    fun grantConsent_isFalseOnHttpErrorAndException() = runTest {
        coEvery { api.grantVoiceConsent(any()) } returns error(500)
        assertFalse(repository.grantConsent())

        coEvery { api.grantVoiceConsent(any()) } throws IOException("brak sieci")
        assertFalse(repository.grantConsent())
    }

    @Test
    fun withdrawConsent_isTrueOnSuccessAndFalseOnFailure() = runTest {
        coEvery { api.withdrawVoiceConsent() } returns Response.success(Unit)
        assertTrue(repository.withdrawConsent())

        coEvery { api.withdrawVoiceConsent() } returns error(500)
        assertFalse(repository.withdrawConsent())

        coEvery { api.withdrawVoiceConsent() } throws IOException("brak sieci")
        assertFalse(repository.withdrawConsent())
        coVerify(exactly = 3) { api.withdrawVoiceConsent() }
    }
}
