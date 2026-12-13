package pl.zpi.seniorassistant.feature.voice

import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.VoiceSession

private const val DEFAULT_TASK_SECONDS = 60
private const val DEFAULT_CTD_MAX_SECONDS = 180
private const val DEFAULT_CTD_MIN_SECONDS = 15

fun VoiceSession.toTaskItems(): List<VoiceTaskItem> =
    recordings.map { recording ->
        val variant = recording.variant
        val task = VoiceTask.valueOf(variant.task)
        val params = variant.params
        VoiceTaskItem(
            recordingId = recording.id,
            task = task,
            instruction = variant.instructionText,
            imageKey = params["image_key"] as? String,
            durationSeconds = if (task == VoiceTask.CTD) {
                params.seconds("max_s") ?: DEFAULT_CTD_MAX_SECONDS
            } else {
                params.seconds("time_limit_s") ?: DEFAULT_TASK_SECONDS
            },
            minSeconds = if (task == VoiceTask.CTD) {
                params.seconds("min_s") ?: DEFAULT_CTD_MIN_SECONDS
            } else {
                0
            }
        )
    }

private fun Map<String, Any>.seconds(key: String): Int? = (this[key] as? Number)?.toInt()

fun voiceImageRes(imageKey: String?): Int? = when (imageKey) {
    "ctd_cookie_theft" -> R.drawable.ctd_cookie_theft
    "ctd_broken_window" -> R.drawable.ctd_broken_window
    "ctd_picnic" -> R.drawable.ctd_picnic
    "ctd_refused_umbrella" -> R.drawable.ctd_refused_umbrella
    "ctd_cat_rescue" -> R.drawable.ctd_cat_rescue
    else -> null
}
