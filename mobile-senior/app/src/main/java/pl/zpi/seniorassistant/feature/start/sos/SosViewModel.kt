package pl.zpi.seniorassistant.feature.start.sos

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.zpi.seniorassistant.data.repository.SosRepository
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

enum class SosState {
    IDLE,
    SENDING,
    SENT,
    FAILED
}

@HiltViewModel
class SosViewModel @Inject constructor(
    private val sosRepository: SosRepository
): ViewModel() {
    private val _state = MutableStateFlow(SosState.IDLE)
    val state: StateFlow<SosState> = _state.asStateFlow()

    private val _hasCaregiverPhone = MutableStateFlow(sosRepository.caregiverPhone() != null)
    val hasCaregiverPhone: StateFlow<Boolean> = _hasCaregiverPhone.asStateFlow()

    init {
        viewModelScope.launch {
            sosRepository.refreshCaregiverPhone()
            _hasCaregiverPhone.value = sosRepository.caregiverPhone() != null
        }
    }

    fun sendSos(onCallCaregiver: (String) -> Unit) {
        if (_state.value == SosState.SENDING) return
        _state.value = SosState.SENDING
        viewModelScope.launch {
            withTimeoutOrNull(PHONE_REFRESH_TIMEOUT) {
                sosRepository.refreshCaregiverPhone()
            }
            val phone = sosRepository.caregiverPhone()
            _hasCaregiverPhone.value = phone != null
            phone?.let(onCallCaregiver)

            val smsSent = sosRepository.sendSms()
            val pushSent = sosRepository.sendSos()
            _state.value = if (smsSent || pushSent) SosState.SENT else SosState.FAILED
        }
    }

    fun reset() {
        _state.value = SosState.IDLE
    }

    private companion object {
        val PHONE_REFRESH_TIMEOUT = 3.seconds
    }
}
