package pl.zpi.seniorassistant.feature.start

import android.os.SystemClock
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.network.PairingClaimRequestDto
import pl.zpi.seniorassistant.core.network.StandaloneSeniorRegisterDto
import pl.zpi.seniorassistant.data.repository.SeniorSession
import retrofit2.HttpException
import java.io.IOException
import java.time.ZoneId
import javax.inject.Inject

// After a failure the camera still sees the code many times a second, so wait before retrying
private const val SCAN_RETRY_DELAY_MS = 3_000L

sealed interface PairingState {
    data object Scanning : PairingState
    data object Connecting : PairingState
    data object CreatingAccount: PairingState
    data class Failed(@StringRes val messageRes: Int) : PairingState
    data object Paired : PairingState
    data object Standalone: PairingState
}

@HiltViewModel
class PairingViewModel @Inject constructor(
    private val api: BackendApiService,
    private val firebaseAuth: FirebaseAuth,
    private val session: SeniorSession
) : ViewModel() {

    private val _state = MutableStateFlow<PairingState>(PairingState.Scanning)
    val state: StateFlow<PairingState> = _state.asStateFlow()

    // A code that can no longer work is not sent again while it stays in front of the camera
    private var usedUpCode: String? = null
    private var retryScanAt = 0L

    fun onCodeScanned(code: String) {
        if (code == usedUpCode || SystemClock.elapsedRealtime() < retryScanAt) return
        claim(code)
    }

    fun onCodeTyped(code: String) = claim(code)

    fun onPairedAcknowledged() {
        _state.value = PairingState.Scanning
        usedUpCode = null
        retryScanAt = 0L
    }

    fun onSkipPairing() {
        if (isBusyOrDone()) return
        if (session.isStandalone() && firebaseAuth.currentUser != null) {
            _state.value = PairingState.Standalone
            return
        }
        _state.value = PairingState.CreatingAccount

        viewModelScope.launch {
            val result = try {
                if (firebaseAuth.currentUser?.isAnonymous != true) {
                    firebaseAuth.signInAnonymously().await()
                }
                api.registerStandaloneSenior(StandaloneSeniorRegisterDto(ZoneId.systemDefault().id))
                session.setStandalone(true)
                PairingState.Standalone
            } catch (e: IOException) {
                PairingState.Failed(R.string.pairing_error_no_connection)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PairingViewModel", "Standalone sign-up failed: ${e.javaClass.simpleName}")
                PairingState.Failed(R.string.pairing_error_generic)
            }
            if (result is PairingState.Failed) signOutUnfinishedAnonymous()
            _state.value = result
        }
    }

    private fun isBusyOrDone(): Boolean = when (_state.value) {
        PairingState.Connecting,
        PairingState.CreatingAccount,
        PairingState.Paired,
        PairingState.Standalone -> true
        else -> false
    }

    private fun signOutUnfinishedAnonymous() {
        if (firebaseAuth.currentUser?.isAnonymous == true) firebaseAuth.signOut()
    }

    private fun claim(code: String) {
        if (isBusyOrDone()) return
        _state.value = PairingState.Connecting

        viewModelScope.launch {
            val result = try {
                val response = api.claimPairingCode(PairingClaimRequestDto(code))
                firebaseAuth.signInWithCustomToken(response.customToken).await()
                session.setStandalone(false)
                PairingState.Paired
            } catch (e: HttpException) {
                if (e.code() == 400) {
                    // Wrong, expired or already used
                    usedUpCode = code
                    PairingState.Failed(R.string.pairing_error_invalid_code)
                } else {
                    PairingState.Failed(R.string.pairing_error_generic)
                }
            } catch (e: IOException) {
                PairingState.Failed(R.string.pairing_error_no_connection)
            } catch (e: FirebaseException) {
                // The backend has used up the code already, so only a new one can help
                usedUpCode = code
                PairingState.Failed(R.string.pairing_error_sign_in)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // An unexpected response, e.g. an HTML page from a captive Wi-Fi portal
                Log.w("PairingViewModel", "Pairing failed: ${e.javaClass.simpleName}")
                PairingState.Failed(R.string.pairing_error_generic)
            }

            if (result is PairingState.Failed) {
                retryScanAt = SystemClock.elapsedRealtime() + SCAN_RETRY_DELAY_MS
            }
            _state.value = result
        }
    }
}
