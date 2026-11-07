package pl.zpi.seniorassistant.data.repository

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import pl.zpi.seniorassistant.data.model.Photo
import javax.inject.Inject

class PhotosRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val baseUri get() = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    suspend fun getPhotos(): List<Photo> = withContext(Dispatchers.IO) {
        queryPhotos(selection = null, selectionArgs = null).sortedByDescending { it.dateTaken }
    }

    suspend fun getPhoto(id: Long): Photo? = withContext(Dispatchers.IO) {
        queryPhotos(
            selection = "${MediaStore.Images.Media._ID} = ?",
            selectionArgs = arrayOf(id.toString())
        ).firstOrNull()
    }

    fun observePhotos(): Flow<List<Photo>> = libraryChanges().map { getPhotos() }

    fun observePhoto(id: Long): Flow<Photo?> = libraryChanges().map { getPhoto(id) }

    private fun libraryChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(baseUri, true, observer)
        trySend(Unit)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun queryPhotos(selection: String?, selectionArgs: Array<String>?): List<Photo> {
        val photos = mutableListOf<Photo>()

        val cursor = context.contentResolver.query(
            baseUri,
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.DATE_ADDED
            ),
            selection,
            selectionArgs,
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

        return photos
    }
}
