package pl.zpi.seniorassistant.feature.start

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.SeniorProfileRepository
import javax.inject.Inject
import pl.zpi.seniorassistant.data.repository.SeniorSession

@HiltViewModel
class StartViewModel @Inject constructor(
    private val seniorProfileRepository: SeniorProfileRepository,
    session: SeniorSession
) : ViewModel() {

    private val _seniorName = MutableStateFlow(seniorProfileRepository.cachedName())
    val seniorName: StateFlow<String?> = _seniorName.asStateFlow()
    val standalone: StateFlow<Boolean> = session.standalone

    init {
        viewModelScope.launch {
            try {
                _seniorName.value = seniorProfileRepository.refreshName()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("StartViewModel", "Could not refresh the senior's name: ${e.javaClass.simpleName}")
            }
        }
    }
}
