package pl.zpi.seniorassistant.data.mms.pdu

import java.io.ByteArrayOutputStream

internal class WspWriter {
    private val out = ByteArrayOutputStream()

    fun octet(value: Int) = apply { out.write(value and 0xFF) }

    fun bytes(data: ByteArray) = apply { out.write(data) }

    fun shortInteger(value: Int) = octet(value or 0x80)

    fun textString(text: String) = apply {
        val data = text.toByteArray(Charsets.UTF_8)
        if (data.isNotEmpty() && (data[0].toInt() and 0xFF) >= 0x80) out.write(QUOTE)
        out.write(data)
        out.write(0)
    }

    fun quotedString(text: String) = apply {
        out.write(QUOTED_STRING)
        out.write(text.toByteArray(Charsets.UTF_8))
        out.write(0)
    }

    fun uintvar(value: Long) = apply {
        val groups = ArrayList<Int>()
        var rest = value
        groups.add((rest and 0x7F).toInt())
        rest = rest ushr 7
        while (rest != 0L) {
            groups.add(((rest and 0x7F) or 0x80).toInt())
            rest = rest ushr 7
        }
        groups.asReversed().forEach { out.write(it) }
    }

    fun valueLength(length: Int) = apply {
        if (length <= 30) {
            out.write(length)
        } else {
            out.write(LENGTH_QUOTE)
            uintvar(length.toLong())
        }
    }

    fun withLength(block: WspWriter.() -> Unit) = apply {
        val inner = WspWriter().apply(block).toByteArray()
        valueLength(inner.size)
        out.write(inner)
    }

    fun toByteArray(): ByteArray = out.toByteArray()

    private companion object {
        const val QUOTE = 0x7F
        const val QUOTED_STRING = 0x22
        const val LENGTH_QUOTE = 31
    }
}
