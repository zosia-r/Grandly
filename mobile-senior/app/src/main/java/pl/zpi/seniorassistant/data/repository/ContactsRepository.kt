package pl.zpi.seniorassistant.data.repository

import android.content.Context
import android.provider.ContactsContract
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.zpi.seniorassistant.data.model.SeniorContact
import javax.inject.Inject

class ContactsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun getContacts(): List<SeniorContact> = withContext(Dispatchers.IO) {
        val contactsList = mutableListOf<SeniorContact>()

        try {
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.STARRED
                ),
                null,
                null,
                null
            )

            cursor?.use {
                val idIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val starredIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)

                while (it.moveToNext()) {
                    val id = if (idIndex >= 0) it.getLong(idIndex) else 0L
                    val name = if (nameIndex >= 0) it.getString(nameIndex) ?: "" else ""
                    val number = if (numberIndex >= 0) it.getString(numberIndex) ?: "" else ""

                    val isFavorite = if (starredIndex >= 0) {
                        it.getInt(starredIndex) == 1
                    } else false

                    if (name.isNotBlank() && number.isNotBlank()) {
                        contactsList.add(
                            SeniorContact(
                                id = id,
                                name = name,
                                number = number,
                                isFavorite = isFavorite
                            )
                        )
                    }
                }
            }

            return@withContext contactsList
                .distinctBy { it.name }
                .sortedWith(compareByDescending<SeniorContact> { it.isFavorite }.thenBy { it.name })

        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error while fetching contacts", e)
            return@withContext emptyList()
        }
    }
}