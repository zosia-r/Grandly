package pl.zpi.seniorassistant.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.zpi.seniorassistant.data.repository.VoiceConsentState
import pl.zpi.seniorassistant.data.repository.VOICE_ALWAYS_AVAILABLE_FOR_TESTING
import pl.zpi.seniorassistant.data.repository.VoiceRecordingRepository
import pl.zpi.seniorassistant.data.repository.VoiceRepository
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

enum class VoiceGateStep { LOADING, LOAD_ERROR, CONSENT, UNAVAILABLE, HUB, EXERCISE }

data class VoiceGateUiState(
    val step: VoiceGateStep = VoiceGateStep.LOADING,
    val consentChecked: Boolean = false,
    val isBusy: Boolean = false,
    val actionError: Boolean = false,
    val withdrawnNotice: Boolean = false,
    val showWithdrawDialog: Boolean = false,
    val exerciseRun: Int = 0,
    val nextWindowText: String? = null
)

@HiltViewModel
class VoiceGateViewModel @Inject constructor(
    private val repository: VoiceRepository,
    private val recordingRepository: VoiceRecordingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceGateUiState())
    val uiState: StateFlow<VoiceGateUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(step = VoiceGateStep.LOADING) }
        viewModelScope.launch {
            val consent = repository.getConsentState()
            val availability = if (consent == VoiceConsentState.ACTIVE && !VOICE_ALWAYS_AVAILABLE_FOR_TESTING) {
                repository.getAvailability()
            } else {
                null
            }
            val blocked = availability != null && !availability.available
            _uiState.update {
                when {
                    consent == null -> it.copy(step = VoiceGateStep.LOAD_ERROR)
                    consent != VoiceConsentState.ACTIVE -> it.copy(step = VoiceGateStep.CONSENT)
                    blocked -> it.copy(
                        step = VoiceGateStep.UNAVAILABLE,
                        nextWindowText = formatNextWindow(availability?.nextWindowStart)
                    )
                    else -> it.copy(step = VoiceGateStep.HUB)
                }
            }
        }
    }

    fun onConsentCheckedChange(checked: Boolean) {
        _uiState.update { it.copy(consentChecked = checked) }
    }

    fun onAcceptClick() {
        val state = _uiState.value
        if (!state.consentChecked || state.isBusy) return

        _uiState.update { it.copy(isBusy = true, actionError = false) }
        viewModelScope.launch {
            val granted = repository.grantConsent()
            _uiState.update {
                if (granted) {
                    it.copy(
                        step = VoiceGateStep.EXERCISE,
                        isBusy = false,
                        withdrawnNotice = false,
                        exerciseRun = it.exerciseRun + 1
                    )
                } else {
                    it.copy(isBusy = false, actionError = true)
                }
            }
        }
    }

    fun onStartExerciseClick() {
        _uiState.update {
            it.copy(step = VoiceGateStep.EXERCISE, actionError = false, exerciseRun = it.exerciseRun + 1)
        }
    }

    fun onWithdrawClick() {
        _uiState.update { it.copy(showWithdrawDialog = true) }
    }

    fun onWithdrawDismiss() {
        _uiState.update { it.copy(showWithdrawDialog = false) }
    }

    fun onWithdrawConfirm() {
        if (_uiState.value.isBusy) return

        _uiState.update { it.copy(showWithdrawDialog = false, isBusy = true, actionError = false) }
        viewModelScope.launch {
            val withdrawn = repository.withdrawConsent()
            if (withdrawn) {
                withContext(Dispatchers.IO) { recordingRepository.clearPendingUploads() }
            }
            _uiState.update {
                if (withdrawn) {
                    it.copy(
                        step = VoiceGateStep.CONSENT,
                        consentChecked = false,
                        isBusy = false,
                        withdrawnNotice = true
                    )
                } else {
                    it.copy(isBusy = false, actionError = true)
                }
            }
        }
    }
}

private fun formatNextWindow(value: String?): String? {
    if (value == null) return null
    return runCatching {
        OffsetDateTime.parse(value)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(Locale.getDefault()))
    }.getOrNull()
}
