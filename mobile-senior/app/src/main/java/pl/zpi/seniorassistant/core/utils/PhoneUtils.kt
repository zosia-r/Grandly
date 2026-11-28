package pl.zpi.seniorassistant.core.utils

object PhoneUtils {

    fun isSamePhoneNumber(num1: String?, num2: String?): Boolean {
        if (num1 == null || num2 == null) return false
        if (isAlphanumericSender(num1) || isAlphanumericSender(num2)) {
            val a1 = num1.trim()
            return a1.isNotEmpty() && a1.equals(num2.trim(), ignoreCase = true)
        }
        val n1 = num1.replace(Regex("\\D"), "")
        val n2 = num2.replace(Regex("\\D"), "")

        val s1 = if (n1.length > 9) n1.takeLast(9) else n1
        val s2 = if (n2.length > 9) n2.takeLast(9) else n2

        return s1 == s2 && s1.isNotEmpty()
    }

    fun isAlphanumericSender(address: String): Boolean = address.any { it.isLetter() }
}