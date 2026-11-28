package app.pult.remote.protocol

/** Length-prefixed protobuf fields used by the Android TV remote. */
object Proto {
    data class Field(val number: Int, val wire: Int, val varint: Long, val bytes: ByteArray)

    fun varint(value: Long): ByteArray {
        val out = ArrayList<Byte>(4)
        var rest = value
        while (rest >= 0x80) {
            out.add(((rest and 0x7F) or 0x80).toByte())
            rest = rest ushr 7
        }
        out.add((rest and 0x7F).toByte())
        return out.toByteArray()
    }

    fun frame(message: ByteArray): ByteArray = varint(message.size.toLong()) + message

    fun fieldVarint(field: Int, value: Long): ByteArray = tag(field, 0) + varint(value)

    fun fieldBytes(field: Int, data: ByteArray): ByteArray =
        tag(field, 2) + varint(data.size.toLong()) + data

    fun fieldString(field: Int, text: String): ByteArray =
        fieldBytes(field, text.toByteArray(Charsets.UTF_8))

    fun parse(message: ByteArray): List<Field> {
        val out = ArrayList<Field>()
        var index = 0
        while (index < message.size) {
            val tagged = readVarint(message, index) ?: return out
            index = tagged.second
            val field = (tagged.first ushr 3).toInt()
            val wire = (tagged.first and 7).toInt()
            when (wire) {
                0 -> {
                    val value = readVarint(message, index) ?: return out
                    index = value.second
                    out.add(Field(field, 0, value.first, ByteArray(0)))
                }
                2 -> {
                    val length = readVarint(message, index) ?: return out
                    index = length.second
                    val size = length.first.toInt()
                    if (size < 0 || index + size > message.size) return out
                    out.add(Field(field, 2, 0, message.copyOfRange(index, index + size)))
                    index += size
                }
                1 -> index += 8
                5 -> index += 4
                else -> return out
            }
        }
        return out
    }

    private fun tag(field: Int, wire: Int): ByteArray = varint((field.toLong() shl 3) or wire.toLong())

    private fun readVarint(message: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var index = start
        while (shift < 64 && index < message.size) {
            val byte = message[index].toInt() and 0xFF
            index += 1
            result = result or ((byte and 0x7F).toLong() shl shift)
            if (byte and 0x80 == 0) return result to index
            shift += 7
        }
        return null
    }
}
