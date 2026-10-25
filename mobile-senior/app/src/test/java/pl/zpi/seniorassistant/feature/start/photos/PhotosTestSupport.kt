package pl.zpi.seniorassistant.feature.start.photos

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import pl.zpi.seniorassistant.data.model.Photo

internal fun testPhotos(count: Int = 3): List<Photo> =
    List(count) {
        Photo(
            id = it + 1L,
            uri = "file:///nonexistent/photo_${it + 1}.jpg",
            dateTaken = 1_000L * (count - it)
        )
    }

internal val photoImage: SemanticsMatcher =
    hasClickAction() and SemanticsMatcher.keyNotDefined(SemanticsProperties.Role)
