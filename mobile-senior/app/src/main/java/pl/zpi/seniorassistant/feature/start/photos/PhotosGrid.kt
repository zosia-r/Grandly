package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.Photo

@Composable
internal fun PhotosGrid(
    photos: List<Photo>,
    onBackClick: () -> Unit,
    onPhotoClick: (Int) -> Unit,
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
            title = stringResource(R.string.photos_all_title),
            onBackClick = onBackClick
        )
        Spacer(modifier = Modifier.height(12.dp))

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val spacing = 12.dp
            val cellHeight = (maxHeight - spacing) / 2

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalArrangement = Arrangement.spacedBy(spacing),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
                    AsyncImage(
                        model = photo.uri,
                        contentDescription = photoDescription(photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(cellHeight)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                            .clickable(
                                onClickLabel = stringResource(R.string.open_photo),
                                role = Role.Button
                            ) { onPhotoClick(index) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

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
