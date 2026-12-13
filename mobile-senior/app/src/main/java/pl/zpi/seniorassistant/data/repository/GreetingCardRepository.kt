package pl.zpi.seniorassistant.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import pl.zpi.seniorassistant.data.network.GreetingCardApiService
import pl.zpi.seniorassistant.data.model.GreetingCardRequest
import pl.zpi.seniorassistant.data.network.GreetingCardRequestDto
import java.io.IOException
import javax.inject.Inject

class GreetingCardException(val httpCode: Int?): Exception()

class GreetingCardRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: GreetingCardApiService
) {
    suspend fun createCard(request: GreetingCardRequest): Result<Uri> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.createGreetingCard(request.toDto())
                val body = response.body()
                if (!response.isSuccessful || body == null) {
                    response.errorBody()?.close()
                    return@withContext Result.failure(GreetingCardException(response.code()))
                }
                body.use { saveToGallery(it) }
            } catch (e: IOException) {
                Result.failure(GreetingCardException(null))
            }
        }

    private fun saveToGallery(body: ResponseBody): Result<Uri> {
        val now = System.currentTimeMillis()
        val mimeType = body.contentType()
            ?.let { "${it.type}/${it.subtype}" }
            ?.takeIf { it.startsWith("image/") }
            ?: "image/png"
        val extension = when (mimeType) {
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            else -> "png"
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "CARD_$now.$extension")
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.DATE_TAKEN, now)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SeniorAssistant")
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return Result.failure(GreetingCardException(null))

        return try {
            resolver.openOutputStream(uri)?.use { output ->
                body.byteStream().use { input -> input.copyTo(output) }
            } ?: throw IOException()
            Result.success(uri)
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            Result.failure(GreetingCardException(null))
        }
    }
}

private fun GreetingCardRequest.toDto() = GreetingCardRequestDto(
    category = category.name,
    character = character,
    text = text,
    notes = notes,
    language = language
)
