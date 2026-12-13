package pl.zpi.seniorassistant.feature.start

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.data.model.SmsMessage
import pl.zpi.seniorassistant.data.repository.ContactsRepository
import pl.zpi.seniorassistant.data.repository.MmsRepository
import pl.zpi.seniorassistant.data.repository.SmsRepository
import javax.inject.Inject
import kotlin.math.abs

@HiltViewModel
class CallViewModel @Inject constructor(
    private val contactsRepository: ContactsRepository,
    private val smsRepository: SmsRepository,
    private val mmsRepository: MmsRepository
) : ViewModel() {

    private val _contacts = MutableStateFlow<List<SeniorContact>>(emptyList())
    val contacts: StateFlow<List<SeniorContact>> = _contacts.asStateFlow()

    private val _isContactsLoading = MutableStateFlow(true)
    val isContactsLoading: StateFlow<Boolean> = _isContactsLoading.asStateFlow()

    private val _messages = MutableStateFlow<List<SmsMessage>>(emptyList())
    val messages: StateFlow<List<SmsMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun fetchContacts() {
        viewModelScope.launch {
            try {
                _contacts.value = contactsRepository.getContacts()
            } finally {
                _isContactsLoading.value = false
            }
        }
    }

    fun onContactsUnavailable() {
        _isContactsLoading.value = false
    }

    fun loadMessages(phoneNumber: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _messages.value = emptyList()
            _messages.value = smsRepository.getMessagesForNumber(phoneNumber)
            _isLoading.value = false
        }
    }

    fun messageChanges(): Flow<Unit> = smsRepository.observeMessageChanges()

    fun sendSms(phoneNumber: String, text: String) = smsRepository.sendSms(phoneNumber, text)

    fun sendMms(phoneNumber: String, imageUris: List<Uri>, text: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val queued = mmsRepository.sendMms(listOf(phoneNumber), imageUris, text) > 0
            if (queued) loadMessages(phoneNumber)
            onResult(queued)
        }
    }

    fun addOptimisticSentMessage(body: String) {
        val tempMessage = SmsMessage(
            id = System.currentTimeMillis(),
            body = body,
            timestamp = System.currentTimeMillis(),
            isFromMe = true
        )
        _messages.update { currentList -> currentList + tempMessage }
    }
}