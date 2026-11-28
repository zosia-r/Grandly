package pl.zpi.seniorassistant.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.WakeUpRepository
import javax.inject.Inject

@HiltViewModel
class WakeUpViewModel @Inject constructor(
    private val repository: WakeUpRepository
): ViewModel() {

    private val _isPending = MutableStateFlow(isPendingNow())
    val isPending: StateFlow<Boolean> = _isPending.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    fun refresh() {
        _isPending.value = isPendingNow()
    }

    private fun isPendingNow(): Boolean = repository.isEnabled() && !repository.isDoneToday()

    fun checkIn() {
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                if (repository.checkIn()) _isPending.value = false
            } finally {
                _isSending.value = false
            }
        }
    }
}