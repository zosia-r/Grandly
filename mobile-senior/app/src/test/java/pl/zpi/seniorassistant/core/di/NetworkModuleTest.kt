package pl.zpi.seniorassistant.core.di

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NetworkModuleTest {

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
