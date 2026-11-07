package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun PhotosFullscreenScreen(
    onReturnClick: () -> Unit,
    viewModel: PhotosFullscreenViewModel = hiltViewModel()
) {
    val loadedPhoto by viewModel.photo.collectAsStateWithLifecycle()
    val photo = loadedPhoto
    if (photo == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    PhotosFullscreen(
        photo = photo,
        onReturnClick = onReturnClick
    )
}
