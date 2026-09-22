package pl.zpi.seniorassistant.data.model

class SeniorContact(
    val id: Long,
    val name: String,
    val number: String
) {
    val initials: String
        get() = name.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString("")
}