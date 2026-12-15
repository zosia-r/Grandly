package pl.zpi.seniorassistant.ui.designsystem

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Composable
fun WordSafeText(
    text: String,
    maxFontSize: TextUnit,
    modifier: Modifier = Modifier,
    minFontSize: TextUnit = 12.sp,
    maxLines: Int = 2,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign = TextAlign.Start
) {
    val resolvedColor = color.takeOrElse { LocalContentColor.current }
    val autoSize = remember(minFontSize, maxFontSize) { WordSafeAutoSize(minFontSize, maxFontSize) }
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = resolvedColor,
            fontWeight = fontWeight,
            textAlign = textAlign,
            lineHeight = 1.2.em
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = autoSize
    )
}

private data class WordSafeAutoSize(
    val minFontSize: TextUnit,
    val maxFontSize: TextUnit,
    val stepSize: TextUnit = 0.5.sp
) : TextAutoSize {

    override fun TextAutoSizeLayoutScope.getFontSize(
        constraints: Constraints,
        text: AnnotatedString
    ): TextUnit {
        val words = text.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        var size = maxFontSize.value
        while (size > minFontSize.value) {
            val fontSize = size.sp
            val everyWordFitsOnOneLine = words.all { word ->
                val wordLayout = performLayout(constraints, AnnotatedString(word), fontSize)
                wordLayout.lineCount == 1 && !wordLayout.hasVisualOverflow
            }
            if (everyWordFitsOnOneLine && !performLayout(constraints, text, fontSize).hasVisualOverflow) {
                return fontSize
            }
            size -= stepSize.value
        }
        return minFontSize
    }
}
