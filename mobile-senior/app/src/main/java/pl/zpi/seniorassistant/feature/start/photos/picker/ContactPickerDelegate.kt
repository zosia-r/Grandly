package pl.zpi.seniorassistant.feature.start.photos.picker

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.ContactsRepository
import pl.zpi.seniorassistant.data.repository.MmsRepository
import javax.inject.Inject

class ContactPickerDelegate @Inject constructor(
    private val contactsRepository: ContactsRepository,
    private val mmsRepository: MmsRepository
) {
    private val _state = MutableStateFlow<ContactPickerState?>(null)
    val state: StateFlow<ContactPickerState?> = _state.asStateFlow()

    private val _sendResult = MutableStateFlow<MediaSendResult?>(null)
    val sendResult: StateFlow<MediaSendResult?> = _sendResult.asStateFlow()

    fun openPicker(scope: CoroutineScope) {
        _state.value = ContactPickerState()
        loadContacts(scope)
    }

    fun loadContacts(scope: CoroutineScope) {
        scope.launch {
            val contacts = contactsRepository.getContacts()
            _state.update { current ->
                current?.copy(contacts = contacts, isLoading = false)
            }
        }
    }

    fun toggleContact(number: String) {
        _state.update { current ->
            val picker = current ?: return@update null
            val selected = if (number in picker.selectedNumbers) {
                picker.selectedNumbers - number
            } else {
                picker.selectedNumbers + number
            }
            picker.copy(selectedNumbers = selected)
        }
    }

    fun dismissPicker() {
        _state.value = null
    }

    fun sendMms(scope: CoroutineScope, imageUri: Uri) {
        val picker = _state.value ?: return
        if (picker.selectedNumbers.isEmpty() || picker.isSending) return

        _state.update { it?.copy(isSending = true) }
        scope.launch {
            val queued = mmsRepository.sendMms(picker.selectedNumbers.toList(), listOf(imageUri), "")
            if (queued > 0) {
                _state.value = null
                _sendResult.value = MediaSendResult.Sent(queued)
            } else {
                _state.update { it?.copy(isSending = false) }
                _sendResult.value = MediaSendResult.Failed
            }
        }
    }

    fun dismissSendResult() {
        _sendResult.value = null
    }
}
