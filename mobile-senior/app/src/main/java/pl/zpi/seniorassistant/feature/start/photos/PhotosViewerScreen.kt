package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.designsystem.MessageDialog
import pl.zpi.seniorassistant.feature.start.photos.picker.ContactPickerPane
import pl.zpi.seniorassistant.feature.start.photos.picker.MediaSendResult

@Composable
fun PhotosViewerScreen(
    onBackClick: () -> Unit,
    onPhotoClick: (Long) -> Unit,
    onTakePhotoClick: () -> Unit,
    viewModel: PhotosViewerViewModel = hiltViewModel()
) {
    val loadedPhotos by viewModel.photos.collectAsStateWithLifecycle()
    val contactPicker by viewModel.contactPicker.collectAsStateWithLifecycle()
    val sendResult by viewModel.sendResult.collectAsStateWithLifecycle()

    val photos = loadedPhotos
    if (photos.isNullOrEmpty()) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    val pagerState = rememberPagerState(
        initialPage = photos.indexOfFirst { it.id == viewModel.initialPhotoId }.coerceAtLeast(0),
        pageCount = { photos.size }
    )

    when (val result = sendResult) {
        is MediaSendResult.Sent -> MessageDialog(
            text = pluralStringResource(R.plurals.photo_sent, result.count, result.count),
            close = viewModel::onSendResultDismissed,
            showIcon = false
        )
        MediaSendResult.Failed -> MessageDialog(
            text = stringResource(R.string.photo_send_failed),
            close = viewModel::onSendResultDismissed
        )
        null -> Unit
    }

    val picker = contactPicker
    if (picker != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            ContactPickerPane(
                state = picker,
                onBackClick = viewModel::onContactPickerDismissed,
                onContactToggled = viewModel::onContactToggled,
                onSendClick = {
                    val currentPhoto = photos.getOrNull(pagerState.currentPage.coerceIn(0, photos.lastIndex))
                    if (currentPhoto != null) {
                        viewModel.onSendToContactsClicked(currentPhoto.uri)
                    }
                },
                onPermissionGranted = viewModel::loadContacts
            )
        }
        return
    }

    PhotosViewer(
        photos = photos,
        pagerState = pagerState,
        onBackClick = onBackClick,
        onSendPhotoClick = viewModel::onSendPhotoClicked,
        onPhotoClick = { onPhotoClick(photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)].id) },
        onTakePhotoClick = onTakePhotoClick
    )
}
