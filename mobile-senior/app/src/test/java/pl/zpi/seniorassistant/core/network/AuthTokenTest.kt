package pl.zpi.seniorassistant.core.network

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GetTokenResult
import io.mockk.every
import io.mockk.mockk
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.Executors

/**
 * AuthInterceptor and TokenAuthenticator on a real OkHttp client and a fake server.
 *
 * Firebase's Tasks.await refuses to run on the main thread, which Robolectric uses for the
 * test itself, so the calls are made on a background thread (like OkHttp does in the app).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AuthTokenTest {

    private lateinit var server: MockWebServer
    private lateinit var firebaseAuth: FirebaseAuth
    private lateinit var user: FirebaseUser
    private lateinit var client: OkHttpClient
    private val executor = Executors.newSingleThreadExecutor()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()

        user = mockk()
        firebaseAuth = mockk()
        every { firebaseAuth.currentUser } returns user

        client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(firebaseAuth))
            .authenticator(TokenAuthenticator(firebaseAuth))
            .build()
    }

    @After
    fun tearDown() {
        executor.shutdown()
        server.shutdown()
    }

    private fun tokenResult(token: String?): com.google.android.gms.tasks.Task<GetTokenResult> {
        val result = mockk<GetTokenResult>()
        every { result.token } returns token
        return Tasks.forResult(result)
    }

    private fun call(): Response =
        executor.submit<Response> {
            client.newCall(Request.Builder().url(server.url("/api/v1/anything")).build()).execute()
        }.get()

    @Test
    fun signedInUser_requestCarriesBearerToken() {
        every { user.getIdToken(false) } returns tokenResult("tok-1")
        server.enqueue(MockResponse().setResponseCode(200))

        val response = call()

        assertEquals(200, response.code)
        assertEquals("Bearer tok-1", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun noSignedInUser_requestGoesWithoutAuthorizationHeader() {
        every { firebaseAuth.currentUser } returns null
        server.enqueue(MockResponse().setResponseCode(200))

        call()

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun tokenWithoutValue_requestGoesWithoutAuthorizationHeader() {
        every { user.getIdToken(false) } returns tokenResult(null)
        server.enqueue(MockResponse().setResponseCode(200))

        call()

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun tokenFetchFails_requestStillGoesWithoutAuthorizationHeader() {
        every { user.getIdToken(false) } returns
            Tasks.forException(IllegalStateException("no token"))
        server.enqueue(MockResponse().setResponseCode(200))

        val response = call()

        assertEquals(200, response.code)
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun unauthorized_retriesOnceWithFreshToken() {
        every { user.getIdToken(false) } returns tokenResult("old")
        every { user.getIdToken(true) } returns tokenResult("fresh")
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200))

        val response = call()

        assertEquals(200, response.code)
        assertEquals(2, server.requestCount)
        assertEquals("Bearer old", server.takeRequest().getHeader("Authorization"))
        assertEquals("Bearer fresh", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun unauthorizedAgainAfterRetry_givesUpAndReturns401() {
        every { user.getIdToken(false) } returns tokenResult("old")
        every { user.getIdToken(true) } returns tokenResult("fresh")
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(401))

        val response = call()

        assertEquals(401, response.code)
        assertEquals("only one retry, no loop", 2, server.requestCount)
    }

    @Test
    fun unauthorized_freshTokenCannotBeFetched_returns401WithoutRetry() {
        every { user.getIdToken(false) } returns tokenResult("old")
        every { user.getIdToken(true) } returns
            Tasks.forException(IllegalStateException("session revoked"))
        server.enqueue(MockResponse().setResponseCode(401))

        val response = call()

        assertEquals(401, response.code)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun unauthorized_noSignedInUser_returns401WithoutRetry() {
        every { firebaseAuth.currentUser } returns null
        server.enqueue(MockResponse().setResponseCode(401))

        val response = call()

        assertEquals(401, response.code)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun otherErrors_areNotRetried() {
        every { user.getIdToken(false) } returns tokenResult("tok-1")
        server.enqueue(MockResponse().setResponseCode(500))

        val response = call()

        assertEquals(500, response.code)
        assertEquals(1, server.requestCount)
    }
}
