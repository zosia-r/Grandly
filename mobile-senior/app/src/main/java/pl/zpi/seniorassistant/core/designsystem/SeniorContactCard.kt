package pl.zpi.seniorassistant.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import pl.zpi.seniorassistant.R
import kotlin.math.abs
import androidx.compose.material.icons.filled.Phone
import androidx.compose.ui.graphics.vector.ImageVector

private val FAVOURITE_TILE_HEIGHT = 200.dp

private val NavyText = Color(0xFF1C1B1F)
private val CallGreen = Color(0xFF4CAF50)
private val MessageBlue = Color(0xFF7B1FA2)
private val StarYellow = Color(0xFFFFC107)

private val avatarColors = listOf(
    Color(0xFF7E57C2),
    Color(0xFF4CAF50),
    Color(0xFFE53935),
    Color(0xFFFF9800),
    Color(0xFF9C27B0)
)

fun avatarColorFor(contactId: Long): Color =
    avatarColors[abs(contactId.hashCode()) % avatarColors.size]

@Composable
private fun photoRequest(photoUri: String?): ImageRequest {
    val context = LocalContext.current
    return remember(photoUri) {
        ImageRequest.Builder(context)
            .data(photoUri)
            .size(Size(512, 512))
            .build()
    }
}

@Composable
private fun ContactAvatar(
    initials: String,
    name: String,
    circleColor: Color,
    photoUri: String?,
    size: Dp,
    initialsSize: TextUnit,
    modifier: Modifier = Modifier,
    photoShape: androidx.compose.ui.graphics.Shape = CircleShape
) {
    if (!photoUri.isNullOrEmpty()) {
        AsyncImage(
            model = photoRequest(photoUri),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(photoShape)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .background(circleColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color.White,
                fontSize = initialsSize,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun FavoriteStar(modifier: Modifier = Modifier, iconSize: Dp? = null) {
    Icon(
        imageVector = Icons.Default.Star,
        contentDescription = stringResource(id = R.string.favorite_contact),
        tint = StarYellow,
        modifier = if (iconSize != null) modifier.size(iconSize) else modifier
    )
}

@Composable
private fun CallButton(
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(vertical = 10.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Center,
    actionIcon: ImageVector = Icons.Default.Phone
) {
    val isMessage = actionIcon != Icons.Default.Phone && actionIcon != Icons.Default.Call
    val buttonColor = if (isMessage) MessageBlue else CallGreen
    val buttonTextRes = if (isMessage) R.string.title_send_sms else R.string.btn_call
    
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = buttonColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = actionIcon,
                contentDescription = stringResource(id = buttonTextRes),
                tint = Color.White,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(id = buttonTextRes),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SeniorFavoriteContactCard(
    initials: String,
    name: String,
    circleColor: Color,
    onCallClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFullWidth: Boolean = false,
    photoUri: String? = null,
    actionIcon: ImageVector = Icons.Default.Phone
) {
    ElevatedCard(
        onClick = onCallClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFFF3E5F5)), // Jasny fioletowy odcień
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 6.dp)
    ) {
        when {
            isFullWidth -> FavoriteFullWidthContent(initials, name, circleColor, photoUri, actionIcon)
            !photoUri.isNullOrEmpty() -> FavoriteTilePhotoContent(name, photoUri, actionIcon)
            else -> FavoriteTileInitialsContent(initials, name, circleColor, actionIcon)
        }
    }
}

@Composable
private fun FavoriteFullWidthContent(
    initials: String,
    name: String,
    circleColor: Color,
    photoUri: String?,
    actionIcon: ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ContactAvatar(
            initials = initials,
            name = name,
            circleColor = circleColor,
            photoUri = photoUri,
            size = if (photoUri.isNullOrEmpty()) 72.dp else 88.dp,
            initialsSize = 28.sp,
            photoShape = RoundedCornerShape(16.dp)
        )

        Spacer(modifier = Modifier.width(16.dp))

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = name,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = NavyText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(6.dp))
            FavoriteStar(iconSize = 24.dp)
        }

        Spacer(modifier = Modifier.width(12.dp))

        CallButton(
            iconSize = 28.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Start,
            actionIcon = actionIcon
        )
    }
}

@Composable
private fun FavoriteTilePhotoContent(name: String, photoUri: String, actionIcon: ImageVector) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(FAVOURITE_TILE_HEIGHT)
    ) {
        AsyncImage(
            model = photoRequest(photoUri),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xCC000000)),
                        startY = 120f
                    )
                )
        )
        FavoriteStar(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            iconSize = 28.dp
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = name,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            CallButton(modifier = Modifier.fillMaxWidth(), actionIcon = actionIcon)
        }
    }
}

@Composable
private fun FavoriteTileInitialsContent(
    initials: String,
    name: String,
    circleColor: Color,
    actionIcon: ImageVector
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(FAVOURITE_TILE_HEIGHT)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            FavoriteStar(
                modifier = Modifier.align(Alignment.TopEnd),
                iconSize = 24.dp
            )
            ContactAvatar(
                initials = initials,
                name = name,
                circleColor = circleColor,
                photoUri = null,
                size = 68.dp,
                initialsSize = 26.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = name,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = NavyText,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(12.dp))

        CallButton(modifier = Modifier.fillMaxWidth(), actionIcon = actionIcon)
    }
}

@Composable
fun SeniorContactCard(
    initials: String,
    name: String,
    circleColor: Color,
    isFavorite: Boolean,
    onCallClick: () -> Unit,
    modifier: Modifier = Modifier,
    photoUri: String? = null,
    actionIcon: ImageVector = Icons.Default.Phone
) {
    val isMessage = actionIcon != Icons.Default.Phone && actionIcon != Icons.Default.Call
    val buttonColor = if (isMessage) MessageBlue else CallGreen

    ElevatedCard(
        onClick = onCallClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ContactAvatar(
                initials = initials,
                name = name,
                circleColor = circleColor,
                photoUri = photoUri,
                size = 64.dp,
                initialsSize = 24.sp
            )

            Spacer(modifier = Modifier.width(16.dp))

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NavyText
                )
                if (isFavorite) {
                    Spacer(modifier = Modifier.width(8.dp))
                    FavoriteStar()
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(buttonColor, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = actionIcon,
                    contentDescription = stringResource(id = R.string.btn_call),
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}
