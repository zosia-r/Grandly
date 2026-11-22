package pl.zpi.seniorassistant.feature.start.photos.greetingCard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.core.network.GreetingCardRequestDto
import pl.zpi.seniorassistant.core.network.GreetingCategory
import pl.zpi.seniorassistant.data.repository.ContactsRepository
import pl.zpi.seniorassistant.data.repository.GreetingCardException
import pl.zpi.seniorassistant.data.repository.GreetingCardRepository
import pl.zpi.seniorassistant.data.repository.MmsRepository
import java.util.Locale
import javax.inject.Inject

private const val MAX_CHARACTER_LENGTH = 60
private const val MAX_TEXT_LENGTH = 60
private const val MAX_NOTES_LENGTH = 200

@HiltViewModel
class GreetingCardViewModel @Inject constructor(
    private val repository: GreetingCardRepository,
    private val contactsRepository: ContactsRepository,
    private val mmsRepository: MmsRepository
): ViewModel() {

    private val _uiState = MutableStateFlow(GreetingCardUiState())
    val uiState: StateFlow<GreetingCardUiState> = _uiState.asStateFlow()

    fun onCategorySelected(category: GreetingCategory) {
        _uiState.update { it.copy(category = category) }
    }

    fun onCategoryCleared() {
        _uiState.update { it.copy(category = null) }
    }

    fun onCharacterChanged(value: String) {
        _uiState.update { it.copy(character = value.take(MAX_CHARACTER_LENGTH)) }
    }

    fun onTextChanged(value: String) {
        _uiState.update { it.copy(text = value.take(MAX_TEXT_LENGTH)) }
    }

    fun onNotesChanged(value: String) {
        _uiState.update { it.copy(notes = value.take(MAX_NOTES_LENGTH)) }
    }

    fun onCreateClicked() {
        val state = _uiState.value
        val category = state.category ?: return
        if (!state.canSubmit) return

        _uiState.update { it.copy(status = GreetingCardStatus.Generating) }

        viewModelScope.launch {
            val request = GreetingCardRequestDto(
                category = category,
                character = state.character.trim(),
                text = state.text.trim(),
                notes = state.notes.trim().ifBlank { null },
                language = if (Locale.getDefault().language == "en") "en" else "pl"
            )
            repository.createCard(request)
                .onSuccess { uri ->
                    _uiState.update { it.copy(status = GreetingCardStatus.Done(uri)) }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(status = GreetingCardStatus.Failed(toError(error))) }
                }
        }
    }

    fun onSendToFriendClicked() {
        _uiState.update { it.copy(contactPicker = ContactPickerState()) }
        loadContacts()
    }

    fun loadContacts() {
        viewModelScope.launch {
            val contacts = contactsRepository.getContacts()
            _uiState.update { state ->
                state.copy(contactPicker = state.contactPicker?.copy(contacts = contacts, isLoading = false))
            }
        }
    }

    fun onContactToggled(number: String) {
        _uiState.update { state ->
            val picker = state.contactPicker ?: return@update state
            val selected = if (number in picker.selectedNumbers) {
                picker.selectedNumbers - number
            } else {
                picker.selectedNumbers + number
            }
            state.copy(contactPicker = picker.copy(selectedNumbers = selected))
        }
    }

    fun onContactPickerDismissed() {
        _uiState.update { it.copy(contactPicker = null) }
    }

    fun onSendToContactsClicked() {
        val state = _uiState.value
        val picker = state.contactPicker ?: return
        val uri = (state.status as? GreetingCardStatus.Done)?.uri ?: return
        if (picker.selectedNumbers.isEmpty() || picker.isSending) return

        _uiState.update { it.copy(contactPicker = picker.copy(isSending = true)) }
        viewModelScope.launch {
            val queued = mmsRepository.sendMms(picker.selectedNumbers.toList(), listOf(uri), "")
            _uiState.update {
                if (queued > 0) {
                    it.copy(contactPicker = null, sendResult = CardSendResult.Sent(queued))
                } else {
                    it.copy(
                        contactPicker = it.contactPicker?.copy(isSending = false),
                        sendResult = CardSendResult.Failed
                    )
                }
            }
        }
    }

    fun onSendResultDismissed() {
        _uiState.update { it.copy(sendResult = null) }
    }

    fun onErrorDismissed() {
        _uiState.update { it.copy(status = GreetingCardStatus.Editing) }
    }

    private fun toError(error: Throwable): GreetingCardError =
        when ((error as? GreetingCardException)?.httpCode) {
            429 -> GreetingCardError.LIMIT_REACHED
            422 -> GreetingCardError.INVALID_DATA
            null -> GreetingCardError.UNKNOWN
            else -> GreetingCardError.SERVER
        }
}