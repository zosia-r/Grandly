package pl.zpi.seniorassistant.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.network.SeniorDto
import retrofit2.HttpException
import retrofit2.Response

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SeniorProfileRepositoryTest {

    private lateinit var context: Context
    private lateinit var api: BackendApiService
    private lateinit var firebaseAuth: FirebaseAuth
    private lateinit var session: SeniorSession
    private lateinit var repository: SeniorProfileRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("senior_assistant_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()

        api = mockk()
        firebaseAuth = mockk(relaxed = true)
        session = mockk(relaxed = true)
        repository = SeniorProfileRepository(context, api, firebaseAuth, session)
    }

    private fun signInAs(uid: String) {
        val user = mockk<FirebaseUser>()
        every { user.uid } returns uid
        every { firebaseAuth.currentUser } returns user
    }

    private fun httpError(code: Int) =
        HttpException(Response.error<Any>(code, "".toResponseBody(null)))

    @Test
    fun refreshName_noSignedInUser_returnsNullWithoutCallingBackend() = runTest {
        every { firebaseAuth.currentUser } returns null

        assertNull(repository.refreshName())

        coVerify(exactly = 0) { api.getSenior(any()) }
    }

    @Test
    fun refreshName_success_returnsFullNameAndAsksForSeniorIdWithoutPrefix() = runTest {
        signInAs("senior:abc-123")
        coEvery { api.getSenior("abc-123") } returns
            SeniorDto("abc-123", "Anna", "Kowalska", "Europe/Warsaw")

        assertEquals("Anna Kowalska", repository.refreshName())
    }

    @Test
    fun refreshName_success_cachesNameAndSavesTimezone() = runTest {
        signInAs("senior:abc-123")
        coEvery { api.getSenior("abc-123") } returns
            SeniorDto("abc-123", "Anna", "Kowalska", "Europe/Warsaw")

        repository.refreshName()

        assertEquals("Anna Kowalska", repository.cachedName())
        verify { session.saveTimezone("Europe/Warsaw") }
    }

    @Test
    fun refreshName_responseWithoutTimezone_doesNotTouchSavedTimezone() = runTest {
        signInAs("senior:abc-123")
        coEvery { api.getSenior("abc-123") } returns
            SeniorDto("abc-123", "Anna", "Kowalska", null)

        repository.refreshName()

        verify(exactly = 0) { session.saveTimezone(any()) }
    }

    @Test
    fun refreshName_responseWithoutNames_returnsCachedNameButStillSavesTimezone() = runTest {
        signInAs("senior:abc-123")
        coEvery { api.getSenior("abc-123") } returnsMany listOf(
            SeniorDto("abc-123", "Anna", "Kowalska", "Europe/Warsaw"),
            SeniorDto("abc-123", null, null, "Europe/London")
        )

        repository.refreshName()

        assertEquals("Anna Kowalska", repository.refreshName())
        verify { session.saveTimezone("Europe/London") }
    }

    @Test
    fun refreshName_unauthorized_signsOutClearsNameAndSessionAndReturnsNull() = runTest {
        signInAs("senior:abc-123")
        coEvery { api.getSenior("abc-123") } returnsMany listOf(
            SeniorDto("abc-123", "Anna", "Kowalska", "Europe/Warsaw")
        ) andThenThrows httpError(401)

        repository.refreshName()
        assertEquals("Anna Kowalska", repository.cachedName())

        assertNull(repository.refreshName())

        assertNull(repository.cachedName())
        verify { session.clear() }
        verify { firebaseAuth.signOut() }
    }

    @Test
    fun refreshName_otherHttpError_isRethrownAndKeepsTheSession() = runTest {
        signInAs("senior:abc-123")
        coEvery { api.getSenior("abc-123") } throws httpError(500)

        try {
            repository.refreshName()
            fail("Expected HttpException")
        } catch (e: HttpException) {
            assertEquals(500, e.code())
        }

        verify(exactly = 0) { firebaseAuth.signOut() }
        verify(exactly = 0) { session.clear() }
    }

    @Test
    fun refreshName_firebaseRevokedUser_signsOutAndReturnsNull() = runTest {
        signInAs("senior:abc-123")
        coEvery { api.getSenior("abc-123") } throws
            FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "revoked")

        assertNull(repository.refreshName())

        verify { session.clear() }
        verify { firebaseAuth.signOut() }
    }

    @Test
    fun cachedName_nothingFetched_returnsNull() {
        assertNull(repository.cachedName())
    }
}
