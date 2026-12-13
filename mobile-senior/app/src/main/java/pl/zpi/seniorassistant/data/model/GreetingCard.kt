package pl.zpi.seniorassistant.data.model

enum class GreetingCategory {
    MORNING,
    EVENING,
    BIRTHDAY,
    NAME_DAY,
    CHRISTMAS,
    EASTER,
    WELL_WISHES,
    THANKS,
    OTHER,
}

data class GreetingCardRequest(
    val category: GreetingCategory,
    val character: String,
    val text: String,
    val notes: String? = null,
    val language: String? = null,
)
