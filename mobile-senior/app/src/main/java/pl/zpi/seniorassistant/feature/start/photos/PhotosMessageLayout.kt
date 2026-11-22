package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.zpi.seniorassistant.R

@Composable
internal fun PhotosMessageLayout(
    state: PhotosUiState,
    onBackClick: () -> Unit,
    onRequestPermission: () -> Unit,
    onTakePhotoClick: () -> Unit,
    onCreateCardClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        PhotosTopBar(
            backText = stringResource(R.string.btn_back),
            title = stringResource(R.string.photos_title),
            onBackClick = onBackClick
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when (state) {
                PhotosUiState.Loading -> {
                    val loadingLabel = stringResource(R.string.photos_loading)
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(64.dp)
                            .semantics { contentDescription = loadingLabel },
                        strokeWidth = 6.dp
                    )
                }
                PhotosUiState.Empty -> {
                    Text(
                        text = stringResource(R.string.photos_empty),
                        fontSize = 24.sp
                    )
                }
                PhotosUiState.PermissionRequired -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.photos_permission_needed),
                            fontSize = 24.sp
                        )
                        Button(
                            onClick = onRequestPermission,
                            modifier = Modifier.padding(top = 16.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_photos_try_again),
                                fontSize = 24.sp
                            )
                        }
                    }
                }
                is PhotosUiState.Success -> Unit
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PhotosTakePhotoButton(
                onClick = onTakePhotoClick,
                fontSize = 16.sp,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 64.dp)
            )
            PhotosCreateCardButton(
                onClick = onCreateCardClick,
                fontSize = 16.sp,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 64.dp)
            )
        }
    }
}
