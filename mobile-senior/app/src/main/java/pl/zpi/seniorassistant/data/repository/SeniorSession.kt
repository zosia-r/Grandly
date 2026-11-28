package pl.zpi.seniorassistant.data.repository

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.DateTimeException
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.content.edit

private const val SENIOR_UID_PREFIX = "senior:"
private const val PREFS_NAME = "senior_assistant_prefs"
private const val KEY_TIMEZONE = "senior_timezone"
private const val KEY_FETCHED_ZONE = "fetched_zone_id"
private const val KEY_STANDALONE = "standalone_senior"
private const val KEY_WAKE_UP_ALERT_TIME = "wake_up_alert_time"

@Singleton
class SeniorSession @Inject constructor(
    @ApplicationContext context: Context,
    private val firebaseAuth: FirebaseAuth
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _standalone = MutableStateFlow(prefs.getBoolean(KEY_STANDALONE, false))
    val standalone: StateFlow<Boolean> = _standalone.asStateFlow()

    fun isStandalone(): Boolean = _standalone.value

    fun setStandalone(value: Boolean) {
        prefs.edit { putBoolean(KEY_STANDALONE, value) }
        _standalone.value = value
    }

    fun seniorId(): String? =
        firebaseAuth.currentUser?.uid
            ?.takeIf { it.startsWith(SENIOR_UID_PREFIX) }
            ?.removePrefix(SENIOR_UID_PREFIX)

    fun zoneId(): ZoneId {
        val name = prefs.getString(KEY_TIMEZONE, null) ?: return ZoneId.systemDefault()
        return try {
            ZoneId.of(name)
        } catch (e: DateTimeException) {
            ZoneId.systemDefault()
        }
    }

    fun saveTimezone(name: String) {
        prefs.edit { putString(KEY_TIMEZONE, name) }
    }

    fun wakeUpAlertTime(): String? = prefs.getString(KEY_WAKE_UP_ALERT_TIME, null)

    fun saveWakeUpAlertTime(value: String?) {
        prefs.edit {
            if (value == null) remove(KEY_WAKE_UP_ALERT_TIME)
            else putString(KEY_WAKE_UP_ALERT_TIME, value)
        }
    }

    fun clear() {
        prefs.edit { remove(KEY_TIMEZONE).remove(KEY_FETCHED_ZONE).remove(KEY_STANDALONE).remove(KEY_WAKE_UP_ALERT_TIME) }
        _standalone.value = false
    }

    fun zoneChangedSinceLastFetch(): Boolean {
        val fetchedWith = prefs.getString(KEY_FETCHED_ZONE, null) ?: return false
        return fetchedWith != zoneId().id
    }

    fun rememberFetchZone() {
        prefs.edit { putString(KEY_FETCHED_ZONE, zoneId().id) }
    }
}