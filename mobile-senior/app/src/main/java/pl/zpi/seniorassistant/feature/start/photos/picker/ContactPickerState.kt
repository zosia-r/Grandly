package pl.zpi.seniorassistant.feature.start.photos.picker

import pl.zpi.seniorassistant.data.model.SeniorContact

sealed interface MediaSendResult {
    data class Sent(val count: Int) : MediaSendResult
    object Failed : MediaSendResult
}

typealias CardSendResult = MediaSendResult

data class ContactPickerState(
    val contacts: List<SeniorContact> = emptyList(),
    val selectedNumbers: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val isSending: Boolean = false
)
