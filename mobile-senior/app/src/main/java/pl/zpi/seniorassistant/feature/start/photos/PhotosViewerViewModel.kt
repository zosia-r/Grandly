package pl.zpi.seniorassistant.feature.start.photos

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import pl.zpi.seniorassistant.data.model.Photo
import pl.zpi.seniorassistant.data.repository.PhotosRepository
import pl.zpi.seniorassistant.feature.start.photos.picker.ContactPickerDelegate
import pl.zpi.seniorassistant.feature.start.photos.picker.ContactPickerState
import pl.zpi.seniorassistant.feature.start.photos.picker.MediaSendResult
import javax.inject.Inject

const val PHOTO_ID_ARG = "photoId"

@HiltViewModel
class PhotosViewerViewModel @Inject constructor(
    photosRepository: PhotosRepository,
    val contactPickerDelegate: ContactPickerDelegate,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val initialPhotoId: Long = savedStateHandle[PHOTO_ID_ARG] ?: 0L

    val photos: StateFlow<List<Photo>?> = photosRepository.observePhotos()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val contactPicker: StateFlow<ContactPickerState?> = contactPickerDelegate.state
    val sendResult: StateFlow<MediaSendResult?> = contactPickerDelegate.sendResult

    fun onSendPhotoClicked() = contactPickerDelegate.openPicker(viewModelScope)
    fun loadContacts() = contactPickerDelegate.loadContacts(viewModelScope)
    fun onContactToggled(number: String) = contactPickerDelegate.toggleContact(number)
    fun onContactPickerDismissed() = contactPickerDelegate.dismissPicker()
    fun onSendToContactsClicked(photoUriString: String) = contactPickerDelegate.sendMms(viewModelScope, Uri.parse(photoUriString))
    fun onSendResultDismissed() = contactPickerDelegate.dismissSendResult()
}
