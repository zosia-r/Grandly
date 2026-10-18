package pl.zpi.seniorassistant.core.di

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NetworkModuleTest {

    @Test
    fun provideRetrofit_createsRetrofitWithCorrectBaseUrlAndConverters() {
        val retrofit = NetworkModule.provideRetrofit()

        assertNotNull(retrofit)
        assertEquals("http://172.16.1.144:8000/", retrofit.baseUrl().toString())
        assertNotNull(retrofit.converterFactories())
    }

    @Test
    fun provideBackendApiService_createsServiceInstance() {
        val retrofit = NetworkModule.provideRetrofit()
        val service = NetworkModule.provideBackendApiService(retrofit)

        assertNotNull(service)
    }
}
