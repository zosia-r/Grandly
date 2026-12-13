package pl.zpi.seniorassistant.core.network

import org.junit.Assert.assertNotNull
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

// The requests themselves (addresses, parameters, bodies) are checked in BackendApiServiceHttpTest
class BackendApiServiceUnitTest {

    @Test
    fun serviceInterface_canBeCreatedByRetrofit() {
        val retrofit = Retrofit.Builder()
            .baseUrl("http://localhost:8080/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val service = retrofit.create(BackendApiService::class.java)

        assertNotNull(service)
    }
}
