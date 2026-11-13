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

const val PHOTO_ID_ARG = "photoId"

@HiltViewModel
class PhotosViewerViewModel @Inject constructor(
    photosRepository: PhotosRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val initialPhotoId: Long = savedStateHandle[PHOTO_ID_ARG] ?: 0L

    val photos: StateFlow<List<Photo>?> = photosRepository.observePhotos()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )
}
