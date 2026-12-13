package pl.zpi.seniorassistant.data.repository

import java.io.File

interface VoiceUploadScheduler {
    fun enqueue(sessionId: String, recordings: List<Pair<String, File>>)
    fun clearAll()
}
