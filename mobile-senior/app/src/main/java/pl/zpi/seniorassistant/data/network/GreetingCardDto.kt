package pl.zpi.seniorassistant.data.network

import com.google.gson.annotations.SerializedName

data class GreetingCardRequestDto(
    @SerializedName("category") val category: String,
    @SerializedName("character") val character: String,
    @SerializedName("text") val text: String,
    @SerializedName("notes") val notes: String? = null,
    @SerializedName("language") val language: String? = null,
)
