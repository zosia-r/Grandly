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

    fun sendSos() {
        if (_state.value == SosState.SENDING) return
        _state.value = SosState.SENDING
        viewModelScope.launch {
            val smsSent = sosRepository.sendSms()
            val pushSent = sosRepository.sendSos()
            _state.value = if (smsSent || pushSent) SosState.SENT else SosState.FAILED
        }
    }

    fun reset() {
        _state.value = SosState.IDLE
    }

    fun careGiverPhone(): String? = sosRepository.caregiverPhone()
}
