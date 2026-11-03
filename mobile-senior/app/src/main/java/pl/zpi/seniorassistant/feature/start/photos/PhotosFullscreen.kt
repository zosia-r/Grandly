package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.Photo
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

internal const val MAX_ZOOM = 5f
internal const val DOUBLE_TAP_ZOOM = 2.5f

internal fun maxOffset(containerSize: IntSize, scale: Float): Offset =
    Offset(
        x = containerSize.width * (scale - 1f) / 2f,
        y = containerSize.height * (scale - 1f) / 2f
    )

internal fun Offset.coerceWithin(max: Offset): Offset =
    Offset(
        x = x.coerceIn(-max.x, max.x),
        y = y.coerceIn(-max.y, max.y)
    )

internal fun doubleTapOffset(containerSize: IntSize, tap: Offset, targetScale: Float): Offset {
    val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
    return ((center - tap) * (targetScale - 1f)).coerceWithin(maxOffset(containerSize, targetScale))
}

@Composable
internal fun PhotosFullscreen(
    photo: Photo,
    onReturnClick: () -> Unit
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val transformState = rememberTransformableState { zoomChange, offsetChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, MAX_ZOOM)

        scale = newScale
        offset = (offset + offsetChange).coerceWithin(maxOffset(containerSize, newScale))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
    ) {
        AsyncImage(
            model = photo.uri,
            contentDescription = photoDescription(photo),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .transformable(state = transformState)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { tap ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = DOUBLE_TAP_ZOOM
                            offset = doubleTapOffset(containerSize, tap, DOUBLE_TAP_ZOOM)
                        }
                    })
                }
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
        PhotosBackButton(
            text = stringResource(R.string.btn_photos_return),
            onClick = onReturnClick,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
        )
    }
}
