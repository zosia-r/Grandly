package pl.zpi.seniorassistant.feature.start.photos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import pl.zpi.seniorassistant.data.model.Photo
import pl.zpi.seniorassistant.data.repository.PhotosRepository
import javax.inject.Inject

@HiltViewModel
class PhotosFullscreenViewModel @Inject constructor(
    photosRepository: PhotosRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val photoId: Long = savedStateHandle[PHOTO_ID_ARG] ?: 0L

    val photo: StateFlow<Photo?> = photosRepository.observePhoto(photoId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )
}
