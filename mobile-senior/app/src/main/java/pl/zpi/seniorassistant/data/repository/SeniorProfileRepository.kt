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

// The backend signs the phone in as "senior:<senior id>"
private const val SENIOR_UID_PREFIX = "senior:"
private const val KEY_SENIOR_NAME = "senior_name"
private const val HTTP_UNAUTHORIZED = 401

@Singleton
class SeniorProfileRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val api: BackendApiService,
    private val firebaseAuth: FirebaseAuth
) {
    private val prefs = context.getSharedPreferences("senior_assistant_prefs", Context.MODE_PRIVATE)

    // The last name fetched, so it shows at once and without the internet
    fun cachedName(): String? = prefs.getString(KEY_SENIOR_NAME, null)

    /**
     * The senior's "First Last" from the backend; null if the phone is not paired.
     *
     * Firebase keeps the session on the phone even after the backend ended it (the caregiver
     * deleted the senior or paired another phone). Then the phone is signed out here, and
     * MainActivity goes back to the QR scanner.
     */
    suspend fun refreshName(): String? {
        val user = firebaseAuth.currentUser ?: return null

        return try {
            try {
                fetchName(user, forceTokenRefresh = false)
            } catch (e: HttpException) {
                if (e.code() != HTTP_UNAUTHORIZED) throw e
                // The cached ID token may be stale; a fresh one tells if the session still holds
                fetchName(user, forceTokenRefresh = true)
            }
        } catch (e: HttpException) {
            if (e.code() != HTTP_UNAUTHORIZED) throw e
            signOut()
            null
        } catch (e: FirebaseAuthInvalidUserException) {
            // Firebase refused to refresh the token: the session was revoked or the user deleted
            signOut()
            null
        }
    }

    private suspend fun fetchName(user: FirebaseUser, forceTokenRefresh: Boolean): String? {
        val idToken = user.getIdToken(forceTokenRefresh).await().token ?: return null
        val senior = api.getSenior("Bearer $idToken", user.uid.removePrefix(SENIOR_UID_PREFIX))
        if (senior.firstName == null || senior.lastName == null) return cachedName()

        val name = "${senior.firstName} ${senior.lastName}"
        prefs.edit().putString(KEY_SENIOR_NAME, name).apply()
        return name
    }

    private fun signOut() {
        prefs.edit().remove(KEY_SENIOR_NAME).apply()
        firebaseAuth.signOut()
    }
}
