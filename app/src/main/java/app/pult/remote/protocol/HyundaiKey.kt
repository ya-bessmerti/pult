package app.pult.remote.protocol

/**
 * Main buttons of the Hyundai TV remote.
 *
 * [ir] is the 32-bit frame in the order it goes out on the wire, most significant bit first.
 * The set is the published Hyundai TV NEC-style driver: 9 ms header, address bytes 00 DF.
 */
enum class HyundaiKey(
    val ir: Long,
    val repeat: Boolean = false,
) {
    POWER(0x00FB38C7),
    NUM_1(0x00FB2AD5),
    NUM_2(0x00FB6897),
    NUM_3(0x00FBA857),
    NUM_4(0x00FB0AF5),
    NUM_5(0x00FB48B7),
    NUM_6(0x00FB8877),
    NUM_7(0x00FB32CD),
    NUM_8(0x00FB708F),
    NUM_9(0x00FBB04F),
    NUM_0(0x00FB30CF),
    VOL_UP(0x00FBD22D, repeat = true),
    VOL_DOWN(0x00FBF20D, repeat = true),
    MUTE(0x00FB10EF),
    CH_UP(0x00FB906F, repeat = true),
    CH_DOWN(0x00FBA05F, repeat = true),
    UP(0x00FB58A7, repeat = true),
    DOWN(0x00FB12ED, repeat = true),
    LEFT(0x00FBE21D, repeat = true),
    RIGHT(0x00FBE01F, repeat = true),
    ENTER(0x00FB609F),
    BACK(0x00FB08F7),
    MENU(0x00FB18E7),
    EXIT(0x00FB50AF),
    GUIDE(0x00FB926D),
    INFO(0x00FB1AE5),
}

/** Android key codes the Android TV remote protocol understands. */
fun HyundaiKey.androidKey(): Int = when (this) {
    HyundaiKey.POWER -> 26
    HyundaiKey.NUM_0 -> 7
    HyundaiKey.NUM_1 -> 8
    HyundaiKey.NUM_2 -> 9
    HyundaiKey.NUM_3 -> 10
    HyundaiKey.NUM_4 -> 11
    HyundaiKey.NUM_5 -> 12
    HyundaiKey.NUM_6 -> 13
    HyundaiKey.NUM_7 -> 14
    HyundaiKey.NUM_8 -> 15
    HyundaiKey.NUM_9 -> 16
    HyundaiKey.VOL_UP -> 24
    HyundaiKey.VOL_DOWN -> 25
    HyundaiKey.MUTE -> 164
    HyundaiKey.CH_UP -> 166
    HyundaiKey.CH_DOWN -> 167
    HyundaiKey.UP -> 19
    HyundaiKey.DOWN -> 20
    HyundaiKey.LEFT -> 21
    HyundaiKey.RIGHT -> 22
    HyundaiKey.ENTER -> 23
    HyundaiKey.BACK -> 4
    HyundaiKey.MENU -> 82
    HyundaiKey.EXIT -> 111
    HyundaiKey.GUIDE -> 172
    HyundaiKey.INFO -> 165
}
