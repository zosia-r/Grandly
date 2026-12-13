package pl.zpi.seniorassistant.core.utils

import android.content.Context
import android.content.Intent
import android.net.Uri

fun dialNumber(context: Context, number: String) {
    if (number.isBlank()) return
    val intent = Intent(Intent.ACTION_DIAL).apply {
        data = Uri.parse("tel:$number")
    }
    context.startActivity(intent)
}

fun makeDirectCall(context: Context, number: String) {
    if (number.isBlank()) return
    val intent = Intent(Intent.ACTION_CALL).apply {
        data = Uri.parse("tel:$number")
    }
    context.startActivity(intent)
}
