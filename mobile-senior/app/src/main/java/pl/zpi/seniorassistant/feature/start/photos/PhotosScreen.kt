package pl.zpi.seniorassistant.feature.start.photos

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zpi.seniorassistant.R

@Composable
fun PhotosScreen(
    onBackClick: () -> Unit,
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

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.loadPhotos()
    }

    PhotosContent(
        state = state,
        onBackClick = onBackClick,
        onRequestPermission = { permissionLauncher.launch(permission) },
        onTakePhotoClick = {
            try {
                cameraLauncher.launch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, R.string.photos_camera_not_found, Toast.LENGTH_SHORT).show()
            }
        }
    )
}

@Composable
internal fun PhotosContent(
    state: PhotosUiState,
    onBackClick: () -> Unit,
    onRequestPermission: () -> Unit,
    onTakePhotoClick: () -> Unit
) {
    when (state) {
        is PhotosUiState.Success -> PhotosGallery(
            photos = state.photos,
            onBackClick = onBackClick,
            onTakePhotoClick = onTakePhotoClick
        )
        else -> PhotosMessageLayout(
            state = state,
            onBackClick = onBackClick,
            onRequestPermission = onRequestPermission,
            onTakePhotoClick = onTakePhotoClick
        )
    }
}
