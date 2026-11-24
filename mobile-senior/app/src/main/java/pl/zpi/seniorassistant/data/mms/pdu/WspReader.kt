package pl.zpi.seniorassistant.data.mms.pdu

import java.nio.charset.Charset

internal class MmsPduException(message: String) : Exception(message)

internal class WspReader(
    private val data: ByteArray,
    start: Int = 0,
    private val end: Int = data.size
) {
    var position: Int = start
        private set

    val hasMore: Boolean get() = position < end

    fun peek(): Int {
        ensure(1)
        return data[position].toInt() and 0xFF
    }

    fun octet(): Int {
        val value = peek()
        position++
        return value
    }

    fun bytes(count: Int): ByteArray {
        ensure(count)
        val result = data.copyOfRange(position, position + count)
        position += count
        return result
    }

    fun rest(): ByteArray = bytes(end - position)

    fun skip(count: Int) {
        ensure(count)
        position += count
    }

    fun seek(target: Int) {
        if (target < position || target > end) throw MmsPduException("Invalid seek")
        position = target
    }

    fun uintvar(): Long {
        var result = 0L
        repeat(5) {
            val b = octet()
            result = (result shl 7) or (b and 0x7F).toLong()
            if ((b and 0x80) == 0) return result
        }
        throw MmsPduException("Uintvar too long")
    }

    fun valueLength(): Int {
        val b = octet()
        return when {
            b <= 30 -> b
            b == 31 -> uintvar().toInt()
            else -> throw MmsPduException("Invalid value length")
        }
    }

    fun longInteger(): Long {
        val length = octet()
        if (length > 8) throw MmsPduException("Long integer too long")
        var result = 0L
        repeat(length) { result = (result shl 8) or octet().toLong() }
        return result
    }

    fun integerValue(): Long {
        val b = peek()
        return if (b >= 0x80) (octet() and 0x7F).toLong() else longInteger()
    }

    fun textString(charset: Charset = Charsets.UTF_8): String {
        if (peek() == 0x7F || peek() == 0x22) position++
        val start = position
        while (octet() != 0) Unit
        return String(data, start, position - start - 1, charset)
    }

    fun encodedString(): String {
        val first = peek()
        if (first == 0) {
            position++
            return ""
        }
        if (first > 31) return textString()
        val length = valueLength()
        if (length == 0) return ""
        ensure(length)
        val stop = position + length
        val charset = MmsCharsets.forMib(integerValue().toInt())
        if (position >= stop) {
            seek(stop)
            return ""
        }
        if (peek() == 0x7F) position++
        val raw = bytes(stop - position)
        var size = raw.size
        while (size > 0 && raw[size - 1] == 0.toByte()) size--
        return String(raw, 0, size, charset)
    }

    fun skipUntilNull() {
        while (octet() != 0) Unit
    }

    fun skipValue() {
        val b = peek()
        when {
            b <= 30 -> skip(1 + b)
            b == 31 -> {
                position++
                skip(uintvar().toInt())
            }
            b <= 127 -> skipUntilNull()
            else -> skip(1)
        }
    }

    private fun ensure(count: Int) {
        if (count < 0 || position + count > end) throw MmsPduException("Unexpected end of PDU")
    }
}
