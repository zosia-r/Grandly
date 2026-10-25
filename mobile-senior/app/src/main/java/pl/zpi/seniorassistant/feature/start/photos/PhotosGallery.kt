package pl.zpi.seniorassistant.feature.start.photos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import pl.zpi.seniorassistant.data.model.Photo

private enum class PhotosMode { Viewer, Grid, Fullscreen }

@Composable
internal fun PhotosGallery(
    photos: List<Photo>,
    onBackClick: () -> Unit,
    onTakePhotoClick: () -> Unit
) {
    var mode by rememberSaveable { mutableStateOf(PhotosMode.Viewer) }
    val pagerState = rememberPagerState(pageCount = { photos.size })
    val scope = rememberCoroutineScope()

    BackHandler(enabled = mode != PhotosMode.Viewer) {
        mode = PhotosMode.Viewer
    }

    when (mode) {
        PhotosMode.Viewer -> PhotosViewer(
            photos = photos,
            pagerState = pagerState,
            onBackClick = onBackClick,
            onShowAllClick = { mode = PhotosMode.Grid },
            onPhotoClick = { mode = PhotosMode.Fullscreen },
            onTakePhotoClick = onTakePhotoClick
        )
        PhotosMode.Grid -> PhotosGrid(
            photos = photos,
            onBackClick = { mode = PhotosMode.Viewer },
            onPhotoClick = { index ->
                mode = PhotosMode.Viewer
                scope.launch { pagerState.scrollToPage(index) }
            },
            onTakePhotoClick = onTakePhotoClick
        )
        PhotosMode.Fullscreen -> PhotosFullscreen(
            photo = photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)],
            onReturnClick = { mode = PhotosMode.Viewer }
        )
    }
}
