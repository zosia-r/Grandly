package pl.zpi.seniorassistant.data.repository

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

private const val PREFS_NAME = "senior_assistant_prefs"
private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"

@Singleton
class AccountRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val firebaseAuth: FirebaseAuth,
    private val session: SeniorSession
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted() {
        prefs.edit { putBoolean(KEY_ONBOARDING_COMPLETED, true) }
    }

    fun needsPairing(): Boolean {
        val user = firebaseAuth.currentUser ?: return true
        return user.isAnonymous && !session.isStandalone()
    }

    fun signedOut(): Flow<Unit> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            if (auth.currentUser == null) trySend(Unit)
        }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }
}
