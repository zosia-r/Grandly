package pl.zpi.seniorassistant.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.VoiceReminderRepository
import javax.inject.Inject

@HiltViewModel
class VoiceReminderViewModel @Inject constructor(
    private val repository: VoiceReminderRepository
) : ViewModel() {

    private val _isDue = MutableStateFlow(VOICE_ALWAYS_AVAILABLE_FOR_TESTING)
    val isDue: StateFlow<Boolean> = _isDue.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _isDue.value = repository.isDue()
        }
    }
}
