package pl.zpi.seniorassistant.feature.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.data.repository.ContactsRepository
import javax.inject.Inject

@HiltViewModel
class CallViewModel @Inject constructor(
    private val contactsRepository: ContactsRepository
) : ViewModel() {

    private val _contacts = MutableStateFlow<List<SeniorContact>>(emptyList())
    val contacts: StateFlow<List<SeniorContact>> = _contacts.asStateFlow()

    fun fetchContacts() {
        viewModelScope.launch {
            _contacts.value = contactsRepository.getFavouriteContacts()
        }
    }
}