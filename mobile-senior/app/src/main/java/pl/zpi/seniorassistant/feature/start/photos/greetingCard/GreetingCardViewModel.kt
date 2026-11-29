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
import pl.zpi.seniorassistant.data.repository.GreetingCardException
import pl.zpi.seniorassistant.data.repository.GreetingCardRepository
import pl.zpi.seniorassistant.feature.start.photos.picker.ContactPickerDelegate
import java.util.Locale
import javax.inject.Inject

private const val MAX_CHARACTER_LENGTH = 60
private const val MAX_TEXT_LENGTH = 60
private const val MAX_NOTES_LENGTH = 200

@HiltViewModel
class GreetingCardViewModel @Inject constructor(
    private val repository: GreetingCardRepository,
    val contactPickerDelegate: ContactPickerDelegate
): ViewModel() {

    private val _uiState = MutableStateFlow(GreetingCardUiState())
    val uiState: StateFlow<GreetingCardUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            contactPickerDelegate.state.collect { pickerState ->
                _uiState.update { it.copy(contactPicker = pickerState) }
            }
        }
        viewModelScope.launch {
            contactPickerDelegate.sendResult.collect { sendResult ->
                _uiState.update { it.copy(sendResult = sendResult) }
            }
        }
    }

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

    fun onSendToFriendClicked() = contactPickerDelegate.openPicker(viewModelScope)
    fun loadContacts() = contactPickerDelegate.loadContacts(viewModelScope)
    fun onContactToggled(number: String) = contactPickerDelegate.toggleContact(number)
    fun onContactPickerDismissed() = contactPickerDelegate.dismissPicker()

    fun onSendToContactsClicked() {
        val uri = (_uiState.value.status as? GreetingCardStatus.Done)?.uri ?: return
        contactPickerDelegate.sendMms(viewModelScope, uri)
    }

    fun onSendResultDismissed() = contactPickerDelegate.dismissSendResult()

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
