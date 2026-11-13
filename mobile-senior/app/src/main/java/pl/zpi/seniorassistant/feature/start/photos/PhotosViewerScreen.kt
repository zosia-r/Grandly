package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun PhotosViewerScreen(
    onBackClick: () -> Unit,
    onPhotoClick: (Long) -> Unit,
    onTakePhotoClick: () -> Unit,
    viewModel: PhotosViewerViewModel = hiltViewModel()
) {
    val loadedPhotos by viewModel.photos.collectAsStateWithLifecycle()
    val photos = loadedPhotos
    if (photos.isNullOrEmpty()) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    val pagerState = rememberPagerState(
        initialPage = photos.indexOfFirst { it.id == viewModel.initialPhotoId }.coerceAtLeast(0),
        pageCount = { photos.size }
    )

    PhotosViewer(
        photos = photos,
        pagerState = pagerState,
        onBackClick = onBackClick,
        onShowAllClick = onBackClick,
        onPhotoClick = { onPhotoClick(photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)].id) },
        onTakePhotoClick = onTakePhotoClick
    )
}
