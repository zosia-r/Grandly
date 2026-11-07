package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import pl.zpi.seniorassistant.data.model.Photo

internal fun testPhotos(count: Int = 3): List<Photo> =
    List(count) {
        Photo(
            id = it + 1L,
            uri = "file:///nonexistent/photo_${it + 1}.jpg",
            dateTaken = 1_000L * (count - it)
        )
    }

// Zdjęcia testowe mają dateTaken w pierwszych sekundach epoki, więc ich opis zawiera rok 1970
// (1969 w strefach na zachód od UTC). Odróżnia je to od przycisków, które też mają rolę.
internal val photoImage: SemanticsMatcher =
    hasClickAction() and (
        hasContentDescription("1970", substring = true) or
            hasContentDescription("1969", substring = true)
        )
