package pl.zpi.seniorassistant.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.notifications.SmsNotificationRouter
import pl.zpi.seniorassistant.core.utils.sendDirectSms
import javax.inject.Inject
import javax.inject.Singleton
import pl.zpi.seniorassistant.R

@Singleton
class SosRepository @Inject constructor(
    private val api: BackendApiService,
    @ApplicationContext private val context: Context,
    private val profileRepository: SeniorProfileRepository
    ) {

    suspend fun sendSos(): Boolean {
        return try {
            val response = api.sendSos()
            if (!response.isSuccessful) {
                Log.w("SosRepository", "SOS rejected: ${response.code()}")
            }
            response.isSuccessful
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SosRepository", "SOS failed", e)
            false
        }
    }

    fun sendSms(): Boolean {
        val number = caregiverPhone() ?: return false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        val message = context.getString(R.string.sos_sms_text, profileRepository.cachedName() ?: context.getString(R.string.sos_sms_default_name))
        sendDirectSms(context, number, message)
        SmsNotificationRouter.saveSentSmsToSystemDb(context, number, message)
        return true
    }

    suspend fun refreshCaregiverPhone() {
        try {
            profileRepository.refreshName()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SosRepository", "Could not refresh caregiver phone: ${e.javaClass.simpleName}")
        }
    }

    fun caregiverPhone(): String? {
        return (profileRepository.cachedCaregiverPhone())
            ?.filter { it.isDigit() || it == '+' }
            ?.takeIf { number -> number.any { it.isDigit() } }
    }
}