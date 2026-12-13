package pl.zpi.seniorassistant.core.network

import com.google.gson.annotations.SerializedName

class TaskCompletionRequest(
    @SerializedName("completed_at")
    val completedAt: String
)