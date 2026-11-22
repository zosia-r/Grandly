package pl.zpi.seniorassistant.core.network

import com.google.gson.annotations.SerializedName

enum class GreetingCategory {
    @SerializedName("MORNING") MORNING,
    @SerializedName("EVENING") EVENING,
    @SerializedName("BIRTHDAY") BIRTHDAY,
    @SerializedName("NAME_DAY") NAME_DAY,
    @SerializedName("CHRISTMAS") CHRISTMAS,
    @SerializedName("EASTER") EASTER,
    @SerializedName("WELL_WISHES") WELL_WISHES,
    @SerializedName("THANKS") THANKS,
    @SerializedName("OTHER") OTHER,
}

data class GreetingCardRequestDto(
    @SerializedName("category") val category: GreetingCategory,
    @SerializedName("character") val character: String,
    @SerializedName("text") val text: String,
    @SerializedName("notes") val notes: String? = null,
    @SerializedName("language") val language: String? = null,
)
