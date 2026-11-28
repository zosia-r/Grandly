package pl.zpi.seniorassistant.data.repository

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.network.WakeUpRequestDto
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private const val PREFS_NAME = "senior_assistant_prefs"
private const val KEY_LAST_WAKE_UP_DATE = "wake_up_last_date"

@Singleton
class WakeUpRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val api: BackendApiService,
    private val session: SeniorSession,
    private val clock: Clock
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isDoneToday(): Boolean =
        prefs.getString(KEY_LAST_WAKE_UP_DATE, null) == today().toString()

    fun isEnabled(): Boolean = session.wakeUpAlertTime() != null

    suspend fun checkIn(): Boolean {
        return try {
            val response = api.checkIn(WakeUpRequestDto(Instant.now(clock).toString()))
            prefs.edit{ putString(KEY_LAST_WAKE_UP_DATE, response.localDate) }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("WakeUpRepository", "Check-in failed", e)
            false
        }
    }

    private fun today(): LocalDate = LocalDate.now(clock.withZone(session.zoneId()))
}