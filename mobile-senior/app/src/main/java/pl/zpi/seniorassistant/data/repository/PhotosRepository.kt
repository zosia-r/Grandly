package pl.zpi.seniorassistant.data.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.zpi.seniorassistant.data.model.Photo
import javax.inject.Inject

class PhotosRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun getPhotos(): List<Photo> = withContext(Dispatchers.IO) {
        val baseUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val photos = mutableListOf<Photo>()

        val cursor = context.contentResolver.query(
            baseUri,
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.DATE_ADDED
            ),
            null,
            null,
            null
        )

        cursor?.use {
            val idColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val takenColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val addedColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

            while (it.moveToNext()) {
                val id = it.getLong(idColumn)
                val taken = it.getLong(takenColumn)
                val added = it.getLong(addedColumn)

                photos.add(
                    Photo(
                        id = id,
                        uri = ContentUris.withAppendedId(baseUri, id).toString(),
                        dateTaken = if (taken > 0) taken else added * 1000
                    )
                )
            }
        }

        photos.sortedByDescending { it.dateTaken }
    }
}