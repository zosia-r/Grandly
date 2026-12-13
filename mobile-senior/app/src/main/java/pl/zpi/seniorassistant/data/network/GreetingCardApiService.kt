package pl.zpi.seniorassistant.data.network

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Streaming

interface GreetingCardApiService {

    @Streaming
    @POST("api/v1/images/generate")
    suspend fun createGreetingCard(@Body body: GreetingCardRequestDto): Response<ResponseBody>
}