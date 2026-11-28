package app.pult.remote.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pult.remote.RemoteViewModel
import app.pult.remote.model.Link
import app.pult.remote.model.RemoteUi
import app.pult.remote.model.Sheet
import app.pult.remote.protocol.RemoteKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val Ink = Color(0xFF0B0B0C)
private val Paper = Color(0xFFE8E8EA)
private val Muted = Color(0xFF9A9AA0)
private val KeyFace = Color(0xFF2A2A2E)
private val PowerRed = Color(0xFFE23D3D)

@Composable
fun RemoteScreen(model: RemoteViewModel) {
    val state by model.state.collectAsState()
    var letters by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun sendLetters() {
        val text = letters.trim()
        if (text.isEmpty()) return
        model.sendText(text)
        letters = ""
        keyboard?.hide()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusLine(state, onConnect = { model.openSheet(Sheet.Connect) })
            LetterBar(
                value = letters,
                onValue = { letters = it },
                focus = focus,
                onSend = ::sendLetters,
                onOpenKeyboard = {
                    focus.requestFocus()
                    keyboard?.show()
                },
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeyRow(
                    listOf(
                        "Питание" to RemoteKey.POWER,
                        "Домой" to RemoteKey.HOME,
                        "Назад" to RemoteKey.RETURN,
                        "Плей" to RemoteKey.PLAY,
                        "Звук" to RemoteKey.MUTE,
                    ),
                    onKey = model::press,
                    modifier = Modifier.weight(0.85f),
                )
                Row(
                    Modifier.weight(2.15f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DirectionPad(model::press, Modifier.weight(1.35f).fillMaxHeight())
                    Column(
                        Modifier.weight(0.7f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        KeyCell("Гром +", RemoteKey.VOL_UP, model::press, Modifier.weight(1f), repeat = true)
                        KeyCell("Гром −", RemoteKey.VOL_DOWN, model::press, Modifier.weight(1f), repeat = true)
                        KeyCell("Кан +", RemoteKey.CH_UP, model::press, Modifier.weight(1f), repeat = true)
                        KeyCell("Кан −", RemoteKey.CH_DOWN, model::press, Modifier.weight(1f), repeat = true)
                    }
                }
                KeyRow(
                    listOf(
                        "1" to RemoteKey.NUM_1,
                        "2" to RemoteKey.NUM_2,
                        "3" to RemoteKey.NUM_3,
                        "4" to RemoteKey.NUM_4,
                        "5" to RemoteKey.NUM_5,
                    ),
                    onKey = model::press,
                    modifier = Modifier.weight(0.7f),
                )
                KeyRow(
                    listOf(
                        "6" to RemoteKey.NUM_6,
                        "7" to RemoteKey.NUM_7,
                        "8" to RemoteKey.NUM_8,
                        "9" to RemoteKey.NUM_9,
                        "0" to RemoteKey.NUM_0,
                    ),
                    onKey = model::press,
                    modifier = Modifier.weight(0.7f),
                )
                KeyRow(
                    listOf(
                        "Источник" to RemoteKey.SOURCE,
                        "HDMI" to RemoteKey.HDMI,
                        "Меню" to RemoteKey.MENU,
                        "Выход" to RemoteKey.EXIT,
                    ),
                    onKey = model::press,
                    modifier = Modifier.weight(0.7f),
                )
                Row(
                    Modifier.weight(0.65f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ColorCell("Красн", Color(0xFFD64545), RemoteKey.RED, model::press, Modifier.weight(1f))
                    ColorCell("Зел", Color(0xFF3CB46A), RemoteKey.GREEN, model::press, Modifier.weight(1f))
                    ColorCell("Жёлт", Color(0xFFE2C14A), RemoteKey.YELLOW, model::press, Modifier.weight(1f))
                    ColorCell("Син", Color(0xFF4C8DFF), RemoteKey.BLUE, model::press, Modifier.weight(1f))
                }
            }
        }
        if (state.sheet == Sheet.Connect) {
            ConnectSheet(state, model)
        }
    }
}

@Composable
private fun StatusLine(state: RemoteUi, onConnect: () -> Unit) {
    val dot = when {
        state.pendingAllow || state.busy -> Color(0xFFE2B340)
        state.link is Link.Network -> Color(0xFF3DDC84)
        state.link is Link.Infrared -> Color(0xFF7EB6FF)
        state.error != null -> PowerRed
        else -> Muted
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Column(Modifier.weight(1f)) {
            Text(
                state.status,
                color = Paper,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = state.error ?: state.hint
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    color = if (state.error != null) PowerRed else Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(KeyFace)
                .remotePress(repeat = false, onPress = onConnect)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .semantics { role = Role.Button; contentDescription = "Связь" },
        ) {
            Text("Связь", color = Paper, fontSize = 14.sp)
        }
    }
}

@Composable
private fun LetterBar(
    value: String,
    onValue: (String) -> Unit,
    focus: FocusRequester,
    onSend: () -> Unit,
    onOpenKeyboard: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValue,
            modifier = Modifier.weight(1f).focusRequester(focus),
            singleLine = true,
            placeholder = { Text("Буквы", color = Muted) },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Send,
            ),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Paper,
                unfocusedTextColor = Paper,
                focusedBorderColor = Paper,
                unfocusedBorderColor = Color(0xFF3A3A40),
                cursorColor = Paper,
            ),
        )
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Paper)
                .remotePress(repeat = false, onPress = onOpenKeyboard)
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .semantics { role = Role.Button; contentDescription = "Открыть клавиатуру" },
        ) {
            Text("АБВ", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF3DDC84))
                .remotePress(repeat = false, onPress = onSend)
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .semantics { role = Role.Button; contentDescription = "Отправить текст" },
        ) {
            Text("Ввод", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun KeyRow(
    keys: List<Pair<String, RemoteKey>>,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        keys.forEach { (label, key) ->
            KeyCell(label, key, onKey, Modifier.weight(1f).fillMaxHeight(), repeat = key.repeat)
        }
    }
}

@Composable
private fun KeyCell(
    label: String,
    key: RemoteKey,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier,
    repeat: Boolean = false,
) {
    val face = if (key == RemoteKey.POWER) Color(0xFF3A2224) else KeyFace
    val ink = if (key == RemoteKey.POWER) PowerRed else Paper
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(face)
            .remotePress(repeat) { onKey(key) }
            .semantics { role = Role.Button; contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ColorCell(
    label: String,
    color: Color,
    key: RemoteKey,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(KeyFace)
            .border(1.5.dp, color, RoundedCornerShape(14.dp))
            .remotePress(repeat = false) { onKey(key) }
            .semantics { role = Role.Button; contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DirectionPad(onKey: (RemoteKey) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpacerCell(Modifier.weight(1f))
            KeyCell("↑", RemoteKey.UP, onKey, Modifier.weight(1f).fillMaxHeight(), repeat = true)
            SpacerCell(Modifier.weight(1f))
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyCell("←", RemoteKey.LEFT, onKey, Modifier.weight(1f).fillMaxHeight(), repeat = true)
            KeyCell("OK", RemoteKey.ENTER, onKey, Modifier.weight(1f).fillMaxHeight())
            KeyCell("→", RemoteKey.RIGHT, onKey, Modifier.weight(1f).fillMaxHeight(), repeat = true)
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpacerCell(Modifier.weight(1f))
            KeyCell("↓", RemoteKey.DOWN, onKey, Modifier.weight(1f).fillMaxHeight(), repeat = true)
            SpacerCell(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SpacerCell(modifier: Modifier) {
    Box(modifier)
}

@Composable
private fun Modifier.remotePress(repeat: Boolean, onPress: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val current = rememberUpdatedState(onPress)
    return this.pointerInput(repeat) {
        detectTapGestures(
            onPress = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                current.value()
                val job = if (repeat) {
                    scope.launch {
                        delay(420)
                        while (isActive) {
                            current.value()
                            delay(140)
                        }
                    }
                } else {
                    null
                }
                try {
                    tryAwaitRelease()
                } finally {
                    job?.cancel()
                }
            },
        )
    }
}
