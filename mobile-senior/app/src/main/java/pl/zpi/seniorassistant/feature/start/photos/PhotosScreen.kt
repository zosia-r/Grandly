package pl.zpi.seniorassistant.feature.start.photos

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun PhotosScreen(
    onBackClick: () -> Unit,
    onPhotoClick: (Long) -> Unit = {},
    onTakePhotoClick: () -> Unit = {},
    onCreateCardClick: () -> Unit = {},
    viewModel: PhotosViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val permission =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.loadPhotos()
        } else {
            viewModel.onPermissionDenied()
        }
    }

    val hasPhotosPermission =
        ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) {
        if (!hasPhotosPermission) permissionLauncher.launch(permission)
        else viewModel.loadPhotos()
    }

    PhotosContent(
        state = state,
        onBackClick = onBackClick,
        onRequestPermission = { permissionLauncher.launch(permission) },
        onPhotoClick = onPhotoClick,
        onTakePhotoClick = onTakePhotoClick,
        onCreateCardClick = onCreateCardClick
    )
}

@Composable
internal fun PhotosContent(
    state: PhotosUiState,
    onBackClick: () -> Unit,
    onRequestPermission: () -> Unit,
    onPhotoClick: (Long) -> Unit,
    onTakePhotoClick: () -> Unit,
    onCreateCardClick: () -> Unit = {}
) {
    when (state) {
        is PhotosUiState.Success -> PhotosGrid(
            photos = state.photos,
            onBackClick = onBackClick,
            onPhotoClick = { index -> onPhotoClick(state.photos[index].id) },
            onTakePhotoClick = onTakePhotoClick,
            onCreateCardClick = onCreateCardClick
        )
        else -> PhotosMessageLayout(
            state = state,
            onBackClick = onBackClick,
            onRequestPermission = onRequestPermission,
            onTakePhotoClick = onTakePhotoClick,
            onCreateCardClick = onCreateCardClick
        )
    }
}
