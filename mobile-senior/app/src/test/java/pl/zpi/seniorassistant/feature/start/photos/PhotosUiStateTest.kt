package pl.zpi.seniorassistant.feature.start.photos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PhotosUiStateTest {

    private val photos = testPhotos(2)

    private fun describe(state: PhotosUiState): String = when (state) {
        PhotosUiState.Loading -> "loading"
        PhotosUiState.PermissionRequired -> "permission"
        PhotosUiState.Empty -> "empty"
        is PhotosUiState.Success -> "success:${state.photos.size}"
    }

    @Test
    fun allVariants_areHandledByExhaustiveWhen() {
        assertEquals("loading", describe(PhotosUiState.Loading))
        assertEquals("permission", describe(PhotosUiState.PermissionRequired))
        assertEquals("empty", describe(PhotosUiState.Empty))
        assertEquals("success:2", describe(PhotosUiState.Success(photos)))
    }

    @Test
    fun dataObjects_areSingletonsWithReadableToString() {
        assertSame(PhotosUiState.Loading, PhotosUiState.Loading)
        assertEquals("Loading", PhotosUiState.Loading.toString())
        assertEquals("PermissionRequired", PhotosUiState.PermissionRequired.toString())
        assertEquals("Empty", PhotosUiState.Empty.toString())
    }

    @Test
    fun differentVariants_areNeverEqual() {
        val states = listOf(
            PhotosUiState.Loading,
            PhotosUiState.PermissionRequired,
            PhotosUiState.Empty,
            PhotosUiState.Success(photos)
        )

        states.forEachIndexed { i, a ->
            states.forEachIndexed { j, b ->
                if (i != j) assertNotEquals(a, b)
            }
        }
    }

    @Test
    fun success_equalityDependsOnPhotoList() {
        assertEquals(PhotosUiState.Success(photos), PhotosUiState.Success(testPhotos(2)))
        assertEquals(PhotosUiState.Success(photos).hashCode(), PhotosUiState.Success(testPhotos(2)).hashCode())
        assertNotEquals(PhotosUiState.Success(photos), PhotosUiState.Success(testPhotos(3)))
    }

    @Test
    fun success_exposesPhotosAndSupportsCopy() {
        val success = PhotosUiState.Success(photos)

        assertEquals(photos, success.photos)
        assertEquals(testPhotos(3), success.copy(photos = testPhotos(3)).photos)
        assertEquals(true, success.toString().contains("Success"))
    }
}
