package pl.zpi.seniorassistant.feature.start.photos.greetingCard

import android.net.Uri
import pl.zpi.seniorassistant.core.network.GreetingCategory
import pl.zpi.seniorassistant.data.model.SeniorContact

enum class GreetingCardError {
    LIMIT_REACHED,
    INVALID_DATA,
    SERVER,
    UNKNOWN
}

sealed interface GreetingCardStatus {
    object Editing: GreetingCardStatus
    object Generating: GreetingCardStatus
    data class Done(val uri: Uri): GreetingCardStatus
    data class Failed(val error: GreetingCardError): GreetingCardStatus
}

sealed interface CardSendResult {
    data class Sent(val count: Int) : CardSendResult
    object Failed : CardSendResult
}

data class ContactPickerState(
    val contacts: List<SeniorContact> = emptyList(),
    val selectedNumbers: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val isSending: Boolean = false
)

data class GreetingCardUiState(
    val category: GreetingCategory? = null,
    val character: String = "",
    val text: String = "",
    val notes: String = "",
    val status: GreetingCardStatus = GreetingCardStatus.Editing,
    val contactPicker: ContactPickerState? = null,
    val sendResult: CardSendResult? = null
) {
    val canSubmit: Boolean
        get() = category != null &&
                character.isNotBlank() &&
                text.isNotBlank() &&
                (category != GreetingCategory.OTHER || notes.isNotBlank()) &&
                status != GreetingCardStatus.Generating
}