package pl.zpi.seniorassistant.data.repository

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.data.network.GreetingCardApiService
import pl.zpi.seniorassistant.data.model.GreetingCardRequest
import pl.zpi.seniorassistant.data.network.GreetingCardRequestDto
import pl.zpi.seniorassistant.data.model.GreetingCategory
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.io.IOException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class GreetingCardRepositoryTest {

    private val resolver = mockk<ContentResolver>(relaxed = true)
    private val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
        override fun getContentResolver(): ContentResolver = resolver
    }
    private val api = mockk<GreetingCardApiService>()
    private val repository = GreetingCardRepository(context, api)

    private val request = GreetingCardRequest(GreetingCategory.BIRTHDAY, "kotek", "Sto lat")
    private val dto = GreetingCardRequestDto("BIRTHDAY", "kotek", "Sto lat")
    private val savedUri = Uri.parse("content://media/external/images/media/7")

    private fun httpCode(result: Result<Uri>): Int? =
        (result.exceptionOrNull() as GreetingCardException).httpCode

    private fun backendReturnsImage(bytes: String = "IMAGE", contentType: String? = "image/png") {
        val body = if (contentType == null) bytes.toResponseBody() else bytes.toResponseBody(contentType.toMediaType())
        coEvery { api.createGreetingCard(dto) } returns Response.success(body)
    }

    @Test
    fun backendError_keepsHttpCode() = runTest {
        coEvery { api.createGreetingCard(dto) } returns Response.error(429, "".toResponseBody())

        val result = repository.createCard(request)

        assertTrue(result.isFailure)
        assertEquals(429, httpCode(result))
    }

    @Test
    fun emptySuccessfulResponse_isFailure() = runTest {
        coEvery { api.createGreetingCard(dto) } returns Response.success<ResponseBody>(null)

        val result = repository.createCard(request)

        assertEquals(200, httpCode(result))
    }

    @Test
    fun noConnection_isFailureWithoutHttpCode() = runTest {
        coEvery { api.createGreetingCard(dto) } throws IOException("offline")

        val result = repository.createCard(request)

        assertNull(httpCode(result))
    }

    @Test
    fun image_isSavedToGalleryAndItsUriReturned() = runTest {
        val output = ByteArrayOutputStream()
        val values = slot<ContentValues>()
        every { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, capture(values)) } returns savedUri
        every { resolver.openOutputStream(savedUri) } returns output
        backendReturnsImage(bytes = "PNGDATA", contentType = "image/png")

        val result = repository.createCard(request)

        assertEquals(savedUri, result.getOrNull())
        assertEquals("PNGDATA", output.toString())
        assertEquals("image/png", values.captured.getAsString(MediaStore.Images.Media.MIME_TYPE))
        assertTrue(values.captured.getAsString(MediaStore.Images.Media.DISPLAY_NAME).endsWith(".png"))
        assertEquals("Pictures/SeniorAssistant", values.captured.getAsString(MediaStore.Images.Media.RELATIVE_PATH))
    }

    @Test
    fun jpegImage_getsJpgExtension() = runTest {
        val values = slot<ContentValues>()
        every { resolver.insert(any(), capture(values)) } returns savedUri
        every { resolver.openOutputStream(savedUri) } returns ByteArrayOutputStream()
        backendReturnsImage(contentType = "image/jpeg")

        repository.createCard(request)

        assertEquals("image/jpeg", values.captured.getAsString(MediaStore.Images.Media.MIME_TYPE))
        assertTrue(values.captured.getAsString(MediaStore.Images.Media.DISPLAY_NAME).endsWith(".jpg"))
    }

    @Test
    fun nonImageContentType_isSavedAsPng() = runTest {
        val values = slot<ContentValues>()
        every { resolver.insert(any(), capture(values)) } returns savedUri
        every { resolver.openOutputStream(savedUri) } returns ByteArrayOutputStream()
        backendReturnsImage(contentType = "application/octet-stream")

        repository.createCard(request)

        assertEquals("image/png", values.captured.getAsString(MediaStore.Images.Media.MIME_TYPE))
    }

    @Test
    fun galleryRefusesInsert_isFailure() = runTest {
        every { resolver.insert(any(), any()) } returns null
        backendReturnsImage()

        val result = repository.createCard(request)

        assertNull(httpCode(result))
    }

    @Test
    fun writeFails_removesHalfSavedImage() = runTest {
        every { resolver.insert(any(), any()) } returns savedUri
        every { resolver.openOutputStream(savedUri) } returns null
        backendReturnsImage()

        val result = repository.createCard(request)

        assertTrue(result.isFailure)
        verify(exactly = 1) { resolver.delete(savedUri, null, null) }
    }
}
