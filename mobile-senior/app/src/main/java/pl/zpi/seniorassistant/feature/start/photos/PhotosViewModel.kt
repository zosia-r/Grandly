package pl.zpi.seniorassistant.feature.start.photos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.repository.PhotosRepository
import javax.inject.Inject

@HiltViewModel
class PhotosViewModel @Inject constructor(
    private val photosRepository: PhotosRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<PhotosUiState>(PhotosUiState.Loading)
    val uiState: StateFlow<PhotosUiState> = _uiState.asStateFlow()

    fun loadPhotos() {
        viewModelScope.launch {
            _uiState.value = PhotosUiState.Loading
            val photos = photosRepository.getPhotos()
            _uiState.value = if (photos.isEmpty()) PhotosUiState.Empty else PhotosUiState.Success(photos)
        }
    }

    fun onPermissionDenied() {
        _uiState.value = PhotosUiState.PermissionRequired
    }
}
