package pl.zpi.seniorassistant.feature.start.photos

import pl.zpi.seniorassistant.data.model.Photo

sealed interface PhotosUiState {
    data object Loading : PhotosUiState
    data object PermissionRequired : PhotosUiState
    data object Empty : PhotosUiState
    data class Success(val photos: List<Photo>) : PhotosUiState
}
