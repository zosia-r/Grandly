package pl.zpi.seniorassistant.data.network

import com.google.gson.annotations.SerializedName

class TaskCompletionRequest(
    @SerializedName("completed_at")
    val completedAt: String
)