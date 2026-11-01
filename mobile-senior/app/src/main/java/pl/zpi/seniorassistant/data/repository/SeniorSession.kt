package pl.zpi.seniorassistant.data.repository

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DateTimeException
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

private const val SENIOR_UID_PREFIX = "senior:"
private const val PREFS_NAME = "senior_assistant_prefs"
private const val KEY_TIMEZONE = "senior_timezone"
private const val KEY_FETCHED_ZONE = "fetched_zone_id"

@Singleton
class SeniorSession @Inject constructor(
    @ApplicationContext context: Context,
    private val firebaseAuth: FirebaseAuth
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun seniorId(): String? =
        firebaseAuth.currentUser?.uid?.removePrefix(SENIOR_UID_PREFIX)

    fun zoneId(): ZoneId {
        val name = prefs.getString(KEY_TIMEZONE, null) ?: return ZoneId.systemDefault()
        return try {
            ZoneId.of(name)
        } catch (e: DateTimeException) {
            ZoneId.systemDefault()
        }
    }

    fun saveTimezone(name: String) {
        prefs.edit().putString(KEY_TIMEZONE, name).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_TIMEZONE).remove(KEY_FETCHED_ZONE).apply()
    }

    fun zoneChangedSinceLastFetch(): Boolean {
        val fetchedWith = prefs.getString(KEY_FETCHED_ZONE, null) ?: return false
        return fetchedWith != zoneId().id
    }

    fun rememberFetchZone() {
        prefs.edit().putString(KEY_FETCHED_ZONE, zoneId().id).apply()
    }
}