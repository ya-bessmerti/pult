package app.pult.remote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pult.remote.RemoteViewModel
import app.pult.remote.model.Link
import app.pult.remote.model.RemoteUi
import app.pult.remote.model.TvInfo
import app.pult.remote.protocol.IrStyle
import app.pult.remote.protocol.RemoteKey

private val Paper = Color(0xFFE8E8EA)
private val Muted = Color(0xFFA0A0A6)
private val Red = Color(0xFFE23D3D)
private val Field = Color(0xFF2A2A2E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectSheet(state: RemoteUi, model: RemoteViewModel) {
    var ip by rememberSaveable { mutableStateOf(state.saved?.host.orEmpty()) }
    ModalBottomSheet(
        onDismissRequest = model::closeSheet,
        containerColor = Color(0xFF1C1C1F),
        contentColor = Paper,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text("Связь", color = Paper, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Bluetooth этого пульта закрыт: телефон не встаёт на его место. Те же кнопки уходят через инфракрасный порт или по Wi-Fi.",
                color = Muted,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(16.dp))
            if (state.pendingAllow) {
                Note(
                    "На телевизоре появится запрос «Pult». Нажмите «Разрешить».",
                    color = Color(0xFFE2B340),
                )
                Spacer(Modifier.height(12.dp))
            }
            InfraredCard(state, model)
            Spacer(Modifier.height(18.dp))
            Text("По Wi-Fi", color = Paper, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Телефон и телевизор в одной сети. Телевизор должен быть включён.",
                color = Muted,
                fontSize = 14.sp,
            )
            state.phoneIp?.let {
                Text("Телефон: $it", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = model::search,
                enabled = !state.searching,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Paper, contentColor = Color(0xFF141416)),
            ) {
                if (state.searching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF141416),
                    )
                    Text("  Ищу в сети…", fontSize = 15.sp)
                } else {
                    Text("Найти телевизор", fontSize = 15.sp)
                }
            }
            state.found.forEach { tv ->
                Spacer(Modifier.height(8.dp))
                TvRow(tv) { model.connect(tv.host) }
            }
            state.saved?.takeIf { saved -> state.found.none { it.host == saved.host } }?.let { saved ->
                Spacer(Modifier.height(8.dp))
                TvRow(saved) { model.connect(saved.host) }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = ip,
                onValueChange = { ip = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("IP телевизора") },
                placeholder = { Text("192.168.0.10") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { model.connect(ip) }),
                colors = fieldColors(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { model.connect(ip) },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E2E32), contentColor = Paper),
            ) {
                Text(if (state.busy) "Подключаюсь…" else "Подключить по IP")
            }
            if (state.link is Link.Network) {
                TextButton(onClick = model::disconnect, modifier = Modifier.fillMaxWidth()) {
                    Text("Отключить Wi-Fi", color = Muted)
                }
            }
            if (state.error != null) {
                Spacer(Modifier.height(8.dp))
                Text(state.error, color = Red, fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "IP смотрите на телевизоре: Настройки → Общие → Сеть → Состояние сети. Чтобы пульт мог включать его по сети, откройте экспертные настройки сети и включите «Сеть в режиме ожидания».",
                color = Muted,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun InfraredCard(state: RemoteUi, model: RemoteViewModel) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF242428), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text("Инфракрасный порт", color = Paper, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        if (state.irAvailable) {
            Text(
                "Наведите верх телефона на телевизор, не дальше двух метров.",
                color = Muted,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = model::useInfrared,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.link is Link.Infrared) Color(0xFF3DDC84) else Paper,
                    contentColor = Color(0xFF141416),
                ),
            ) {
                Text(if (state.link is Link.Infrared) "Сейчас команды идут через ИК" else "Управлять через ИК")
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StyleChip("Samsung", state.irStyle == IrStyle.SAMSUNG) { model.setIrStyle(IrStyle.SAMSUNG) }
                StyleChip("NEC", state.irStyle == IrStyle.NEC) { model.setIrStyle(IrStyle.NEC) }
            }
            Text(
                "Если телевизор молчит, переключите сигнал на NEC.",
                color = Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            Text(
                "В этом телефоне нет инфракрасного порта. Управляйте по Wi-Fi.",
                color = Muted,
                fontSize = 14.sp,
            )
        }
    }
}

@Composable
private fun StyleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) {
        Text(
            label,
            color = if (selected) Paper else Muted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun TvRow(tv: TvInfo, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF242428), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(tv.title, color = Paper, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        val subtitle = listOf(tv.model, tv.host).filter { it.isNotBlank() }.joinToString(" · ")
        if (subtitle.isNotBlank()) {
            Text(subtitle, color = Muted, fontSize = 13.sp)
        }
        TextButton(onClick = onClick, modifier = Modifier.align(Alignment.End)) {
            Text("Подключить")
        }
    }
}

@Composable
private fun Note(text: String, color: Color) {
    Text(
        text,
        color = color,
        fontSize = 14.sp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(12.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PadSheet(state: RemoteUi, model: RemoteViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    val digits = listOf(
        "1" to RemoteKey.NUM_1,
        "2" to RemoteKey.NUM_2,
        "3" to RemoteKey.NUM_3,
        "4" to RemoteKey.NUM_4,
        "5" to RemoteKey.NUM_5,
        "6" to RemoteKey.NUM_6,
        "7" to RemoteKey.NUM_7,
        "8" to RemoteKey.NUM_8,
        "9" to RemoteKey.NUM_9,
    )
    ModalBottomSheet(
        onDismissRequest = model::closeSheet,
        containerColor = Color(0xFF1C1C1F),
        contentColor = Paper,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text("Цифры", color = Paper, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            digits.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, key) ->
                        Digit(label, Modifier.weight(1f)) { model.press(key) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Digit("Пред.", Modifier.weight(1f)) { model.press(RemoteKey.PRE_CH) }
                Digit("0", Modifier.weight(1f)) { model.press(RemoteKey.NUM_0) }
                Digit("Ок", Modifier.weight(1f)) { model.press(RemoteKey.ENTER) }
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val extras = listOf(
                    "Источник" to RemoteKey.SOURCE,
                    "HDMI" to RemoteKey.HDMI,
                    "Без звука" to RemoteKey.MUTE,
                    "Гид" to RemoteKey.GUIDE,
                    "Меню" to RemoteKey.MENU,
                    "Выход" to RemoteKey.EXIT,
                    "Инфо" to RemoteKey.INFO,
                )
                extras.forEach { (label, key) ->
                    OutlinedButton(onClick = { model.press(key) }) {
                        Text(label, color = Paper)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Текст на телевизор") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    model.sendText(text)
                    text = ""
                }),
                colors = fieldColors(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    model.sendText(text)
                    text = ""
                },
                enabled = state.link is Link.Network,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Paper, contentColor = Color(0xFF141416)),
            ) {
                Text("Отправить")
            }
            Text(
                "Цифры работают и через ИК. Строка поиска уходит только по Wi-Fi.",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun Digit(label: String, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Field, contentColor = Paper),
    ) {
        Text(label, fontSize = 16.sp)
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Paper,
    unfocusedTextColor = Paper,
    focusedBorderColor = Paper,
    unfocusedBorderColor = Color(0xFF3A3A40),
    focusedLabelColor = Muted,
    unfocusedLabelColor = Muted,
    cursorColor = Paper,
)
