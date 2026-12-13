package pl.zpi.seniorassistant.core.di

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import io.mockk.mockk
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import pl.zpi.seniorassistant.core.network.AuthInterceptor
import pl.zpi.seniorassistant.core.network.TokenAuthenticator
import org.junit.Test

class NetworkModuleTest {

    private val authInterceptor = mockk<AuthInterceptor>()
    private val tokenAuthenticator = mockk<TokenAuthenticator>()

    @Test
    fun provideOkHttpClient_stopsWaitingForAnUnreachableServerAfterFiveSeconds() {
        val client = NetworkModule.provideOkHttpClient(authInterceptor, tokenAuthenticator)

        assertEquals(5_000, client.connectTimeoutMillis)
    }

    @Test
    fun provideOkHttpClient_stopsWaitingForASilentServerAfterTenSeconds() {
        val client = NetworkModule.provideOkHttpClient(authInterceptor, tokenAuthenticator)

        assertEquals(10_000, client.readTimeoutMillis)
    }

    @Test
    fun provideOkHttpClient_givesUpOnTheWholeCallAfterFifteenSeconds() {
        val client = NetworkModule.provideOkHttpClient(authInterceptor, tokenAuthenticator)

        assertEquals(15_000, client.callTimeoutMillis)
    }

    @Test
    fun provideOkHttpClient_usesTheGivenInterceptorAndAuthenticator() {
        val client = NetworkModule.provideOkHttpClient(authInterceptor, tokenAuthenticator)

        assertTrue(client.interceptors.contains(authInterceptor))
        assertSame(tokenAuthenticator, client.authenticator)
    }

    @Test
    fun provideRetrofit_usesTheGivenHttpClient() {
        val client = OkHttpClient()
        val retrofit = NetworkModule.provideRetrofit(client)

        assertEquals(client, retrofit.callFactory())
    }

    @Test
    fun provideBackendApiService_createsServiceInstance() {
        val retrofit = NetworkModule.provideRetrofit(OkHttpClient())
        val service = NetworkModule.provideBackendApiService(retrofit)

        assertNotNull(service)
    }
}
