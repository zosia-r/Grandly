package pl.zpi.seniorassistant.core.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager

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

fun sendDirectSms(context: Context, number: String, message: String) {
    if (number.isBlank() || message.isBlank()) return

    try {
        val smsManager = context.getSystemService(SmsManager::class.java)
        smsManager?.sendTextMessage(number, null, message, null, null)
    } catch (e: Exception) {
        e.printStackTrace()
    }
}