package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.zpi.seniorassistant.R
import androidx.compose.ui.platform.LocalConfiguration
import pl.zpi.seniorassistant.ui.designsystem.FitText
import pl.zpi.seniorassistant.ui.designsystem.LimitedFontScale
import pl.zpi.seniorassistant.data.model.Photo
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter


@Composable
internal fun PhotosTopBar(
    backText: String,
    title: String?,
    onBackClick: () -> Unit
) {
    LimitedFontScale {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhotosBackButton(text = backText, onClick = onBackClick)
            if (title != null) {
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 24.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }
        }
    }
}

@Composable
internal fun PhotosBackButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.elevatedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp
        )
    }
}

@Composable
internal fun PhotosTakePhotoButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding
    ) {
        Icon(
            Icons.Default.PhotoCamera,
            contentDescription = null
        )
        Spacer(modifier = Modifier.width(8.dp))
        FitText(
            text = stringResource(R.string.btn_photos_take),
            fontSize = fontSize,
            color = LocalContentColor.current,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun PhotosCreateCardButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding
    ) {
        Icon(
            Icons.Default.AutoAwesome,
            contentDescription = null
        )
        Spacer(modifier = Modifier.width(8.dp))
        FitText(
            text = stringResource(R.string.btn_photos_create_card),
            fontSize = fontSize,
            color = LocalContentColor.current,
            textAlign = TextAlign.Center
        )
    }
}


@Composable
internal fun photoDescription(photo: Photo): String {
    val date = Instant.ofEpochMilli(photo.dateTaken).atZone(ZoneId.systemDefault())
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("d MMMM yyyy", locale) }
    return stringResource(R.string.photo_description, formatter.format(date))
}
