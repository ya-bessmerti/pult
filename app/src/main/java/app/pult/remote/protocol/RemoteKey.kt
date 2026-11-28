package app.pult.remote.protocol

/**
 * Buttons on the Samsung Smart Remote.
 *
 * [ws] is the key name of the TV's local remote API.
 * [ir] is the 32-bit code shared by Samsung TVs (address E0E0 plus the command).
 * [repeat] is true for keys that should fire again while the finger is held.
 */
enum class RemoteKey(
    val ws: String,
    val ir: Long,
    val repeat: Boolean = false,
) {
    POWER("KEY_POWER", 0xE0E040BF),
    NUM_1("KEY_1", 0xE0E020DF),
    NUM_2("KEY_2", 0xE0E0A05F),
    NUM_3("KEY_3", 0xE0E0609F),
    NUM_4("KEY_4", 0xE0E010EF),
    NUM_5("KEY_5", 0xE0E0906F),
    NUM_6("KEY_6", 0xE0E050AF),
    NUM_7("KEY_7", 0xE0E030CF),
    NUM_8("KEY_8", 0xE0E0B04F),
    NUM_9("KEY_9", 0xE0E0708F),
    NUM_0("KEY_0", 0xE0E08877),
    PRE_CH("KEY_PRECH", 0xE0E0C837),
    VOL_UP("KEY_VOLUP", 0xE0E0E01F, repeat = true),
    VOL_DOWN("KEY_VOLDOWN", 0xE0E0D02F, repeat = true),
    MUTE("KEY_MUTE", 0xE0E0F00F),
    CH_UP("KEY_CHUP", 0xE0E048B7, repeat = true),
    CH_DOWN("KEY_CHDOWN", 0xE0E008F7, repeat = true),
    UP("KEY_UP", 0xE0E006F9, repeat = true),
    DOWN("KEY_DOWN", 0xE0E08679, repeat = true),
    LEFT("KEY_LEFT", 0xE0E0A659, repeat = true),
    RIGHT("KEY_RIGHT", 0xE0E046B9, repeat = true),
    ENTER("KEY_ENTER", 0xE0E016E9),
    RETURN("KEY_RETURN", 0xE0E01AE5),
    HOME("KEY_HOME", 0xE0E09E61),
    PLAY("KEY_PLAY", 0xE0E0E21D),
    SOURCE("KEY_SOURCE", 0xE0E0807F),
    GUIDE("KEY_GUIDE", 0xE0E0F20D),
    MENU("KEY_MENU", 0xE0E058A7),
    EXIT("KEY_EXIT", 0xE0E0B44B),
    INFO("KEY_INFO", 0xE0E0F807),
    HDMI("KEY_HDMI", 0xE0E0D12E),
    RED("KEY_RED", 0xE0E036C9),
    GREEN("KEY_GREEN", 0xE0E028D7),
    YELLOW("KEY_YELLOW", 0xE0E0A857),
    BLUE("KEY_CYAN", 0xE0E06897),
}

enum class IrStyle { SAMSUNG, NEC }
