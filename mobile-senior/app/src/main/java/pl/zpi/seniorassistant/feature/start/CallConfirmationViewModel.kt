package pl.zpi.seniorassistant.feature.start

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.ContactsRepository
import javax.inject.Inject

@HiltViewModel
class CallConfirmationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    contactsRepository: ContactsRepository
) : ViewModel() {

    private val _photoUri = MutableStateFlow<String?>(null)
    val photoUri: StateFlow<String?> = _photoUri.asStateFlow()

    init {
        val contactId = savedStateHandle.get<Long>("contactId") ?: 0L
        if (contactId != 0L) {
            viewModelScope.launch {
                _photoUri.value = contactsRepository.getPhotoUri(contactId)
            }
        }
    }
}
