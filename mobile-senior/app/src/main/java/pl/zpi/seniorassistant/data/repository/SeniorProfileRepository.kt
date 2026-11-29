package pl.zpi.seniorassistant.data.repository

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import pl.zpi.seniorassistant.core.network.BackendApiService
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.content.edit

// The backend signs the phone in as "senior:<senior id>"
private const val SENIOR_UID_PREFIX = "senior:"
private const val KEY_SENIOR_NAME = "senior_name"
private const val KEY_CAREGIVER_PHONE = "caregiver_phone"
private const val HTTP_UNAUTHORIZED = 401

@Singleton
class SeniorProfileRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val api: BackendApiService,
    private val firebaseAuth: FirebaseAuth,
    private val session: SeniorSession
) {
    private val prefs = context.getSharedPreferences("senior_assistant_prefs", Context.MODE_PRIVATE)

    // The last name fetched, so it shows at once and without the internet
    fun cachedName(): String? = prefs.getString(KEY_SENIOR_NAME, null)

    fun cachedCaregiverPhone(): String? = prefs.getString(KEY_CAREGIVER_PHONE, null)
    /**
     * The senior's "First Last" from the backend; null if the phone is not paired.
     *
     * Firebase keeps the session on the phone even after the backend ended it (the caregiver
     * deleted the senior or paired another phone). Then the phone is signed out here, and
     * MainActivity goes back to the QR scanner.
     */
    suspend fun refreshName(): String? {
        if (session.isStandalone()) return null
        val user = firebaseAuth.currentUser ?: return null

        return try {
            fetchName(user)
        } catch (e: HttpException) {
            if (e.code() != HTTP_UNAUTHORIZED) throw e
            signOut()
            null
        } catch (e: FirebaseAuthInvalidUserException) {
            signOut()
            null
        }
    }

    private suspend fun fetchName(user: FirebaseUser): String? {
        val senior = api.getSenior(user.uid.removePrefix(SENIOR_UID_PREFIX))
        senior.timezone?.let { session.saveTimezone(it) }
        session.saveWakeUpAlertTime(senior.wakeUpAlertTime)
        if (!senior.caregiverPhone.isNullOrBlank()) {
            prefs.edit { putString(KEY_CAREGIVER_PHONE, senior.caregiverPhone) }
        } else {
            prefs.edit { remove(KEY_CAREGIVER_PHONE) }
        }
        if (senior.firstName == null || senior.lastName == null) return cachedName()

        val name = "${senior.firstName} ${senior.lastName}"
        prefs.edit { putString(KEY_SENIOR_NAME, name) }
        return name
    }

    private fun signOut() {
        prefs.edit { remove(KEY_SENIOR_NAME).remove(KEY_CAREGIVER_PHONE) }
        session.clear()
        firebaseAuth.signOut()
    }
}
