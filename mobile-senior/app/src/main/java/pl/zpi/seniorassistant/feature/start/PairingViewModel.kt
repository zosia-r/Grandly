package pl.zpi.seniorassistant.feature.start

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.repository.PairingError
import pl.zpi.seniorassistant.data.repository.PairingRepository
import pl.zpi.seniorassistant.data.repository.PairingResult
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
    private val repository: PairingRepository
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
        if (repository.hasStandaloneAccount()) {
            _state.value = PairingState.Standalone
            return
        }
        _state.value = PairingState.CreatingAccount

        viewModelScope.launch {
            _state.value = when (val result = repository.registerStandalone()) {
                PairingResult.Success -> PairingState.Standalone
                is PairingResult.Failure -> PairingState.Failed(messageFor(result.error))
            }
        }
    }

    private fun isBusyOrDone(): Boolean = when (_state.value) {
        PairingState.Connecting,
        PairingState.CreatingAccount,
        PairingState.Paired,
        PairingState.Standalone -> true
        else -> false
    }

    private fun claim(code: String) {
        if (isBusyOrDone()) return
        _state.value = PairingState.Connecting

        viewModelScope.launch {
            val result = when (val outcome = repository.claimCode(code)) {
                PairingResult.Success -> PairingState.Paired
                is PairingResult.Failure -> {
                    if (outcome.error == PairingError.INVALID_CODE || outcome.error == PairingError.SIGN_IN) {
                        usedUpCode = code
                    }
                    PairingState.Failed(messageFor(outcome.error))
                }
            }

            if (result is PairingState.Failed) {
                retryScanAt = SystemClock.elapsedRealtime() + SCAN_RETRY_DELAY_MS
            }
            _state.value = result
        }
    }

    @StringRes
    private fun messageFor(error: PairingError): Int = when (error) {
        PairingError.INVALID_CODE -> R.string.pairing_error_invalid_code
        PairingError.NO_CONNECTION -> R.string.pairing_error_no_connection
        PairingError.SIGN_IN -> R.string.pairing_error_sign_in
        PairingError.GENERIC -> R.string.pairing_error_generic
    }
}
