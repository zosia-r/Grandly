package pl.zpi.seniorassistant.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseException
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.data.network.BackendApiService
import pl.zpi.seniorassistant.data.network.PairingClaimRequestDto
import pl.zpi.seniorassistant.data.network.PairingClaimResponseDto
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PairingRepositoryTest {

    private val api = mockk<BackendApiService>()
    private val firebaseAuth = mockk<FirebaseAuth>(relaxed = true)
    private val session = mockk<SeniorSession>(relaxed = true)
    private val repository = PairingRepository(api, firebaseAuth, session)

    private fun httpError(code: Int) =
        HttpException(Response.error<Any>(code, "".toResponseBody()))

    @Test
    fun claimCode_success_signsInAndLeavesStandaloneMode() = runTest {
        coEvery { api.claimPairingCode(PairingClaimRequestDto("ABC")) } returns PairingClaimResponseDto("token", "s1")
        every { firebaseAuth.signInWithCustomToken("token") } returns Tasks.forResult(mockk<AuthResult>())

        assertEquals(PairingResult.Success, repository.claimCode("ABC"))
        verify(exactly = 1) { session.setStandalone(false) }
    }

    @Test
    fun claimCode_badRequest_isInvalidCode() = runTest {
        coEvery { api.claimPairingCode(any()) } throws httpError(400)

        assertEquals(PairingResult.Failure(PairingError.INVALID_CODE), repository.claimCode("ABC"))
    }

    @Test
    fun claimCode_otherHttpError_isGeneric() = runTest {
        coEvery { api.claimPairingCode(any()) } throws httpError(500)

        assertEquals(PairingResult.Failure(PairingError.GENERIC), repository.claimCode("ABC"))
    }

    @Test
    fun claimCode_noNetwork_isNoConnection() = runTest {
        coEvery { api.claimPairingCode(any()) } throws IOException("offline")

        assertEquals(PairingResult.Failure(PairingError.NO_CONNECTION), repository.claimCode("ABC"))
    }

    @Test
    fun claimCode_firebaseRejectsToken_isSignInError() = runTest {
        coEvery { api.claimPairingCode(any()) } returns PairingClaimResponseDto("token", "s1")
        every { firebaseAuth.signInWithCustomToken("token") } returns Tasks.forException(FirebaseException("rejected"))

        assertEquals(PairingResult.Failure(PairingError.SIGN_IN), repository.claimCode("ABC"))
    }

    @Test
    fun registerStandalone_success_marksSessionAsStandalone() = runTest {
        val user = mockk<FirebaseUser> { every { isAnonymous } returns true }
        every { firebaseAuth.currentUser } returns user
        coEvery { api.registerStandaloneSenior(any()) } returns mockk()

        assertEquals(PairingResult.Success, repository.registerStandalone())
        verify(exactly = 1) { session.setStandalone(true) }
        verify(exactly = 0) { firebaseAuth.signOut() }
    }

    @Test
    fun registerStandalone_failure_signsOutTheUnfinishedAnonymousUser() = runTest {
        val user = mockk<FirebaseUser> { every { isAnonymous } returns true }
        every { firebaseAuth.currentUser } returns user
        coEvery { api.registerStandaloneSenior(any()) } throws IOException("offline")

        assertEquals(PairingResult.Failure(PairingError.NO_CONNECTION), repository.registerStandalone())
        verify(exactly = 1) { firebaseAuth.signOut() }
    }

    @Test
    fun hasStandaloneAccount_needsBothStandaloneSessionAndUser() {
        every { session.isStandalone() } returns true
        every { firebaseAuth.currentUser } returns null
        assertFalse(repository.hasStandaloneAccount())

        every { firebaseAuth.currentUser } returns mockk()
        assertTrue(repository.hasStandaloneAccount())
    }
}
