package pl.zpi.seniorassistant.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import pl.zpi.seniorassistant.data.repository.VOICE_ALWAYS_AVAILABLE_FOR_TESTING
import pl.zpi.seniorassistant.data.repository.voiceReminderPeriodStart
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private const val PREFS_NAME = "senior_assistant_prefs"
private const val KEY_LAST_COMPLETED_PERIOD = "voice_last_completed_period"
private const val REASON_NO_CONSENT = "NO_CONSENT"

@Singleton
class VoiceReminderRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    private val voiceRepository: VoiceRepository,
    private val session: SeniorSession
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    suspend fun isDue(): Boolean {
        if (session.isStandalone()) return false
        if (VOICE_ALWAYS_AVAILABLE_FOR_TESTING) return true
        val availability = voiceRepository.getAvailability() ?: return isDueLocally()
        return availability.available || availability.reason == REASON_NO_CONSENT
    }

    fun markCompleted() {
        val currentPeriod = voiceReminderPeriodStart(LocalDate.now(clock))
        prefs.edit().putString(KEY_LAST_COMPLETED_PERIOD, currentPeriod.toString()).apply()
    }

    private fun isDueLocally(): Boolean {
        val currentPeriod = voiceReminderPeriodStart(LocalDate.now(clock))
        val lastCompleted = prefs.getString(KEY_LAST_COMPLETED_PERIOD, null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return lastCompleted == null || lastCompleted.isBefore(currentPeriod)
    }
}
