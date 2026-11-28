package app.pult.remote.protocol

/**
 * Samsung TVs read a 32-bit frame at 38 kHz.
 * The usual header is 4.5 ms on and 4.5 ms off (the "Samsung" timing).
 * Some sets still answer the classic NEC header, 9 ms on and 4.5 ms off.
 * Bits are sent most significant bit first. A 1 is a long gap, a 0 is a short gap.
 */
object SamsungIr {
    const val FREQUENCY = 38_000

    private const val BIT_MARK = 560
    private const val ONE_SPACE = 1_690
    private const val ZERO_SPACE = 560
    private const val GAP = 28_800

    fun pattern(code: Long, style: IrStyle, frames: Int = 1): IntArray {
        require(frames >= 1)
        val headerMark = if (style == IrStyle.NEC) 9_000 else 4_500
        val frame = ArrayList<Int>(67)
        frame += headerMark
        frame += 4_500
        for (bit in 31 downTo 0) {
            frame += BIT_MARK
            frame += if (((code ushr bit) and 1L) == 1L) ONE_SPACE else ZERO_SPACE
        }
        frame += BIT_MARK
        if (frames == 1) return frame.toIntArray()
        val out = ArrayList<Int>(frames * 68)
        repeat(frames) { index ->
            out.addAll(frame)
            if (index != frames - 1) out += GAP
        }
        return out.toIntArray()
    }

    /** Reads the first frame back. Used by tests and ignores the header length. */
    fun decode(pattern: IntArray): Long {
        var code = 0L
        var index = 2
        repeat(32) {
            val space = pattern[index + 1]
            code = (code shl 1) or if (space > 1_000) 1L else 0L
            index += 2
        }
        return code
    }
}
