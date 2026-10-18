package pl.zpi.seniorassistant.data.model

data class SeniorContact(
    val id: Long,
    val name: String,
    val number: String,
    val isFavorite: Boolean,
    val photoUri: String? = null
) {
    val initials: String
        get() = name.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString("")
}