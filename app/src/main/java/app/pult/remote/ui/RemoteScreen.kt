package app.pult.remote.ui

import app.pult.remote.BuildConfig

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pult.remote.RemoteViewModel
import app.pult.remote.model.Link
import app.pult.remote.model.RemoteUi
import app.pult.remote.model.Sheet
import app.pult.remote.model.TvBrand
import app.pult.remote.protocol.HyundaiKey
import app.pult.remote.protocol.RemoteKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val Bg = Color(0xFF0B0D13)
private val FaceTop = Color(0xFF242938)
private val Face = Color(0xFF1B1F2B)
private val FaceDeep = Color(0xFF141824)
private val Ink = Color(0xFFF4F5FA)
private val Muted = Color(0xFF9298A8)
private val Accent = Color(0xFF168BFF)
private val PowerRed = Color(0xFFFF4055)
private val Live = Color(0xFF22D66B)
private val Amber = Color(0xFFFFD43B)
private val BlueKey = Color(0xFF3D8BFF)
private val Line = Color(0xFF32384A)
private val SheetBg = Color(0xFF12151C)

private val FaceBrush = Brush.verticalGradient(listOf(FaceTop, Face))

@Composable
fun RemoteScreen(model: RemoteViewModel) {
    val state by model.state.collectAsState()
    var numbers by rememberSaveable { mutableStateOf(false) }
    var keyboard by rememberSaveable { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF10131C), Bg, Color(0xFF090B10)),
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val fit = screenFit(maxWidth, maxHeight, state.brand == TvBrand.HYUNDAI)
            val side = fit.side
            val gap = fit.gap
            val content = maxWidth - side * 2
            val headerH = fit.headerH
            val tabH = fit.tabH
            val pillH = fit.pillH
            val powerH = fit.powerH
            val iconH = fit.iconH
            val rowH = fit.rowH
            val dockH = fit.dockH
            val rockerH = fit.rockerH
            val pad = fit.pad
            val wing = ((content - pad) / 2).coerceAtLeast(0.dp)
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = side)
                    .padding(top = 2.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                    BrandTabs(
                        selected = state.brand,
                        onSelect = model::selectBrand,
                        modifier = Modifier.fillMaxWidth().height(tabH),
                    )
                    if (state.brand == TvBrand.HYUNDAI) {
                        HyundaiBody(
                            state = state,
                            model = model,
                            headerH = headerH,
                            powerH = powerH,
                            pad = pad,
                            iconH = iconH,
                            rockerH = rockerH,
                            rockerW = fit.rockerW,
                            cluster = fit.cluster,
                            dockH = dockH,
                            onNumbers = { numbers = true },
                        )
                    } else {
                    Header(
                        state,
                        onSettings = { model.openSheet(Sheet.Connect) },
                        onUpdate = model::updateApp,
                        modifier = Modifier.fillMaxWidth().height(headerH),
                    )
                    Row(
                        Modifier.fillMaxWidth().height(pillH),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActionPill(
                            glyph = Glyph.Keyboard,
                            label = "Клавиатура",
                            onPress = { keyboard = true },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        KeyMenu(
                            glyph = Glyph.Grid,
                            label = "Доп. функции",
                            items = listOf(
                                "Меню" to RemoteKey.MENU,
                                "Выход" to RemoteKey.EXIT,
                                "Гид" to RemoteKey.GUIDE,
                                "Информация" to RemoteKey.INFO,
                                "Предыдущий канал" to RemoteKey.PRE_CH,
                                "HDMI" to RemoteKey.HDMI,
                            ),
                            onKey = model::press,
                            modifier = Modifier.weight(1.15f).fillMaxHeight(),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().height(powerH).padding(end = wing),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PowerButton(powerH) { model.press(RemoteKey.POWER) }
                        ColorOrb(powerH, model::press)
                    }
                    Box(Modifier.fillMaxWidth().height(pad), contentAlignment = Alignment.Center) {
                        Joypad(
                            pad = pad,
                            onUp = { model.press(RemoteKey.UP) },
                            onDown = { model.press(RemoteKey.DOWN) },
                            onLeft = { model.press(RemoteKey.LEFT) },
                            onRight = { model.press(RemoteKey.RIGHT) },
                            onOk = { model.press(RemoteKey.ENTER) },
                        )
                        RoundLabel(
                            "123",
                            Modifier.align(Alignment.CenterStart).size(minOf(42.dp, pad * 0.28f)),
                            onPress = { numbers = true },
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().height(iconH),
                        horizontalArrangement = Arrangement.spacedBy(fit.cluster, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RoundIcon(Glyph.Back, "Назад", RemoteKey.RETURN, iconH, model::press)
                        RoundIcon(Glyph.Home, "Домой", RemoteKey.HOME, iconH, model::press)
                        RoundIcon(Glyph.Play, "Плей", RemoteKey.PLAY, iconH, model::press)
                    }
                    Row(
                        Modifier.fillMaxWidth().height(rockerH),
                        horizontalArrangement = Arrangement.spacedBy(fit.cluster, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Rocker(
                            title = "Громкость",
                            up = RemoteKey.VOL_UP,
                            middle = RemoteKey.MUTE,
                            down = RemoteKey.VOL_DOWN,
                            middleGlyph = Glyph.Speaker,
                            onKey = model::press,
                            width = fit.rockerW,
                            modifier = Modifier.fillMaxHeight(),
                        )
                        Rocker(
                            title = "Каналы",
                            up = RemoteKey.CH_UP,
                            middle = RemoteKey.PRE_CH,
                            down = RemoteKey.CH_DOWN,
                            middleGlyph = null,
                            onKey = model::press,
                            width = fit.rockerW,
                            modifier = Modifier.fillMaxHeight(),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().height(rowH),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ColorChip("Красн", PowerRed, RemoteKey.RED, model::press, Modifier.weight(1f).fillMaxHeight())
                        ColorChip("Зел", Live, RemoteKey.GREEN, model::press, Modifier.weight(1f).fillMaxHeight())
                        ColorChip("Жёлт", Amber, RemoteKey.YELLOW, model::press, Modifier.weight(1f).fillMaxHeight())
                        ColorChip("Син", BlueKey, RemoteKey.BLUE, model::press, Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        Modifier.fillMaxWidth().height(rowH),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NavChip(Glyph.Back, "Назад", RemoteKey.RETURN, model::press, Modifier.weight(1f).fillMaxHeight())
                        NavChip(Glyph.Home, "Домой", RemoteKey.HOME, model::press, Modifier.weight(1f).fillMaxHeight())
                        NavChip(Glyph.Play, "Плей", RemoteKey.PLAY, model::press, Modifier.weight(1f).fillMaxHeight())
                    }
                    Dock(model::press, dockH)
                    }
            }
        }
        if (state.sheet == Sheet.Connect) {
            if (state.brand == TvBrand.HYUNDAI) HyundaiSheet(state, model) else ConnectSheet(state, model)
        }
        if (numbers && state.brand == TvBrand.HYUNDAI) {
            HyundaiDigits(onKey = model::pressHyundai, onClose = { numbers = false })
        } else if (numbers) {
            NumberSheet(onKey = model::press, onClose = { numbers = false })
        }
        if (keyboard) {
            KeyboardSheet(
                error = state.error,
                onSend = { text ->
                    if (text.isNotBlank()) {
                        model.sendText(text)
                        keyboard = false
                    }
                },
                onClose = { keyboard = false },
            )
        }
    }
}

@Composable
private fun Header(
    state: RemoteUi,
    onSettings: () -> Unit,
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
    showSettings: Boolean = true,
) {
    val link = state.link
    val title = when {
        state.brand == TvBrand.HYUNDAI -> "Hyundai"
        link is Link.Network -> link.info.title
        else -> state.saved?.title ?: "Samsung"
    }
    val hyundai = state.brand == TvBrand.HYUNDAI
    val connecting = if (hyundai) {
        state.busy || state.searching || state.awaitingCode
    } else {
        state.busy || state.searching || state.pendingAllow
    }
    val live = if (hyundai) state.atvReady else link is Link.Network
    val screenOff = hyundai && state.atvReady && !state.atvOn
    val samsungOff = !hyundai && state.asleep
    val dotTarget = when {
        screenOff && !connecting -> Amber
        samsungOff && !connecting -> Amber
        live && !connecting -> Live
        !hyundai && link is Link.Infrared -> Accent
        connecting -> Amber
        state.error != null -> PowerRed
        else -> Muted
    }
    val dot by animateColorAsState(dotTarget, label = "dot")
    val pulse = rememberInfiniteTransition(label = "pulse")
    val alpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "alpha",
    )
    val status = when {
        !hyundai && state.pendingAllow -> "Ждём разрешение"
        hyundai && state.awaitingCode && !state.error.isNullOrBlank() -> state.error
        hyundai && state.awaitingCode -> "Код на экране"
        connecting -> state.status
        !state.updateMessage.isNullOrBlank() -> state.updateMessage
        samsungOff && !connecting && !live -> "Выключен"
        state.error != null && !live -> state.error
        screenOff -> "Выключен"
        live -> "Подключено"
        !hyundai && link is Link.Infrared -> "ИК-порт"
        else -> state.status
    }
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(28.dp))
                .background(FaceBrush)
                .border(1.dp, Line, RoundedCornerShape(28.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlyphIcon(Glyph.Tv, Accent, Modifier.size(26.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        title,
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        BuildConfig.VERSION_NAME,
                        color = Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .graphicsLayer { this.alpha = if (connecting) alpha else 1f }
                            .clip(CircleShape)
                            .background(dot),
                    )
                    Text(
                        status,
                        color = if (state.error != null && !live) PowerRed else Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Pressable(
            onPress = onUpdate,
            modifier = Modifier.fillMaxHeight(),
            shape = RoundedCornerShape(18.dp),
            description = "Обновить приложение",
        ) {
            Text(
                when {
                    state.updateBusy -> "Жду"
                    state.updateReady -> "Поставить"
                    else -> "Обновить"
                },
                color = Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }
        if (showSettings) {
            Pressable(
                onPress = onSettings,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                shape = CircleShape,
                description = "Настройки связи",
            ) {
                GlyphIcon(Glyph.Settings, Ink, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun BrandTabs(selected: TvBrand, onSelect: (TvBrand) -> Unit, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BrandTab("Samsung", selected == TvBrand.SAMSUNG, Modifier.weight(1f).fillMaxHeight()) {
            onSelect(TvBrand.SAMSUNG)
        }
        BrandTab("Hyundai", selected == TvBrand.HYUNDAI, Modifier.weight(1f).fillMaxHeight()) {
            onSelect(TvBrand.HYUNDAI)
        }
    }
}

@Composable
private fun BrandTab(label: String, selected: Boolean, modifier: Modifier, onPress: () -> Unit) {
    Pressable(
        onPress = onPress,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        brush = if (selected) {
            Brush.verticalGradient(listOf(Color(0xFF2A3650), Color(0xFF1B2436)))
        } else {
            FaceBrush
        },
        border = Brush.linearGradient(
            listOf(if (selected) Accent else Color(0xFF3A4154), if (selected) Accent.copy(alpha = 0.4f) else Line),
        ),
        description = label,
    ) {
        Text(label, color = if (selected) Ink else Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun HyundaiBody(
    state: RemoteUi,
    model: RemoteViewModel,
    headerH: Dp,
    powerH: Dp,
    pad: Dp,
    iconH: Dp,
    rockerH: Dp,
    rockerW: Dp,
    cluster: Dp,
    dockH: Dp,
    onNumbers: () -> Unit,
) {
    Header(
        state,
        onSettings = { model.openSheet(Sheet.Connect) },
        onUpdate = model::updateApp,
        modifier = Modifier.fillMaxWidth().height(headerH),
    )
    Row(
        Modifier.fillMaxWidth().height(powerH),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PowerButton(powerH) { model.pressHyundai(HyundaiKey.POWER) }
        RoundAction(Glyph.Speaker, "Без звука", powerH) { model.pressHyundai(HyundaiKey.MUTE) }
    }
    Box(Modifier.fillMaxWidth().height(pad), contentAlignment = Alignment.Center) {
        Joypad(
            pad = pad,
            onUp = { model.pressHyundai(HyundaiKey.UP) },
            onDown = { model.pressHyundai(HyundaiKey.DOWN) },
            onLeft = { model.pressHyundai(HyundaiKey.LEFT) },
            onRight = { model.pressHyundai(HyundaiKey.RIGHT) },
            onOk = { model.pressHyundai(HyundaiKey.ENTER) },
        )
        RoundLabel(
            "123",
            Modifier.align(Alignment.CenterStart).size(minOf(42.dp, pad * 0.28f)),
            onPress = onNumbers,
        )
    }
    Row(
        Modifier.fillMaxWidth().height(iconH),
        horizontalArrangement = Arrangement.spacedBy(cluster, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundAction(Glyph.Back, "Назад", iconH) { model.pressHyundai(HyundaiKey.BACK) }
        RoundAction(Glyph.Grid, "Меню", iconH) { model.pressHyundai(HyundaiKey.MENU) }
        RoundAction(Glyph.Source, "Выход", iconH) { model.pressHyundai(HyundaiKey.EXIT) }
    }
    Row(
        Modifier.fillMaxWidth().height(rockerH),
        horizontalArrangement = Arrangement.spacedBy(cluster, Alignment.CenterHorizontally),
    ) {
        HyundaiRocker(
            title = "Громкость",
            up = HyundaiKey.VOL_UP,
            middle = HyundaiKey.MUTE,
            down = HyundaiKey.VOL_DOWN,
            middleGlyph = Glyph.Speaker,
            onKey = model::pressHyundai,
            width = rockerW,
            modifier = Modifier.fillMaxHeight(),
        )
        HyundaiRocker(
            title = "Каналы",
            up = HyundaiKey.CH_UP,
            middle = null,
            down = HyundaiKey.CH_DOWN,
            middleGlyph = null,
            onKey = model::pressHyundai,
            width = rockerW,
            modifier = Modifier.fillMaxHeight(),
        )
    }
    HyundaiDock(model::pressHyundai, dockH)
}

@Composable
private fun RoundAction(glyph: Glyph, label: String, size: Dp, onPress: () -> Unit) {
    Pressable(
        onPress = onPress,
        modifier = Modifier.size(size),
        shape = CircleShape,
        description = label,
    ) {
        GlyphIcon(glyph, Ink, Modifier.size(size * 0.42f))
    }
}

@Composable
private fun HyundaiRocker(
    title: String,
    up: HyundaiKey,
    middle: HyundaiKey?,
    down: HyundaiKey,
    middleGlyph: Glyph?,
    onKey: (HyundaiKey) -> Unit,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(FaceBrush)
                .border(1.dp, Line, RoundedCornerShape(28.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HyundaiKeyFace(up, onKey, Modifier.fillMaxWidth().weight(1f)) {
                GlyphIcon(if (up == HyundaiKey.CH_UP) Glyph.ChevronUp else Glyph.Plus, Ink, Modifier.size(20.dp))
            }
            if (middle != null) {
                HyundaiKeyFace(middle, onKey, Modifier.fillMaxWidth().weight(0.85f)) {
                    if (middleGlyph != null) GlyphIcon(middleGlyph, Muted, Modifier.size(22.dp))
                }
            } else {
                Box(Modifier.fillMaxWidth().weight(0.85f), contentAlignment = Alignment.Center) {
                    Text("P", color = Muted, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            }
            HyundaiKeyFace(down, onKey, Modifier.fillMaxWidth().weight(1f)) {
                GlyphIcon(if (down == HyundaiKey.CH_DOWN) Glyph.ChevronDown else Glyph.Minus, Ink, Modifier.size(20.dp))
            }
        }
        Text(title, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun HyundaiKeyFace(
    key: HyundaiKey,
    onKey: (HyundaiKey) -> Unit,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Pressable(
        onPress = { onKey(key) },
        modifier = modifier,
        repeat = key.repeat,
        shape = RoundedCornerShape(0.dp),
        brush = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
        border = null,
        description = key.name,
        content = content,
    )
}

@Composable
private fun HyundaiDock(onKey: (HyundaiKey) -> Unit, height: Dp) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(26.dp))
            .background(FaceBrush)
            .border(1.dp, Line, RoundedCornerShape(26.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HyundaiDockSlot("Инфо", Modifier.weight(1f).fillMaxHeight()) { onKey(HyundaiKey.INFO) }
        Box(Modifier.width(1.dp).height(height * 0.45f).background(Line))
        HyundaiDockSlot("Гид", Modifier.weight(1f).fillMaxHeight()) { onKey(HyundaiKey.GUIDE) }
    }
}

@Composable
private fun HyundaiDockSlot(label: String, modifier: Modifier, onPress: () -> Unit) {
    Pressable(
        onPress = onPress,
        modifier = modifier,
        shape = RoundedCornerShape(0.dp),
        brush = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
        border = null,
        description = label,
    ) {
        Text(label, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HyundaiDigits(onKey: (HyundaiKey) -> Unit, onClose: () -> Unit) {
    val digits = listOf(
        "1" to HyundaiKey.NUM_1,
        "2" to HyundaiKey.NUM_2,
        "3" to HyundaiKey.NUM_3,
        "4" to HyundaiKey.NUM_4,
        "5" to HyundaiKey.NUM_5,
        "6" to HyundaiKey.NUM_6,
        "7" to HyundaiKey.NUM_7,
        "8" to HyundaiKey.NUM_8,
        "9" to HyundaiKey.NUM_9,
    )
    ModalBottomSheet(onDismissRequest = onClose, containerColor = SheetBg, contentColor = Ink) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Цифры", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            digits.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, key) ->
                        SheetKey(label, { onKey(key) }, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetKey("0", { onKey(HyundaiKey.NUM_0) }, Modifier.weight(1f).fillMaxHeight())
                SheetKey("Ок", { onKey(HyundaiKey.ENTER) }, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun ActionPill(
    glyph: Glyph,
    label: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
        Pressable(
            onPress = onPress,
            modifier = modifier.fillMaxHeight(),
            shape = RoundedCornerShape(24.dp),
            description = label,
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlyphIcon(glyph, Ink, Modifier.size(18.dp))
            Text(label, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun KeyMenu(
    glyph: Glyph,
    label: String,
    items: List<Pair<String, RemoteKey>>,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Pressable(
            onPress = { open = true },
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(24.dp),
            description = label,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlyphIcon(glyph, Ink, Modifier.size(18.dp))
                Text(
                    label,
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                GlyphIcon(Glyph.ChevronDown, Muted, Modifier.size(14.dp))
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = Color(0xFF252A38),
        ) {
            items.forEach { (name, key) ->
                DropdownMenuItem(
                    text = { Text(name, color = Ink, fontSize = 15.sp) },
                    onClick = {
                        open = false
                        onKey(key)
                    },
                )
            }
        }
    }
}

@Composable
private fun Dock(onKey: (RemoteKey) -> Unit, height: Dp) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(26.dp))
            .background(FaceBrush)
            .border(1.dp, Line, RoundedCornerShape(26.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockSlot(
            glyph = Glyph.Bell,
            label = "Звук",
            items = listOf("Без звука" to RemoteKey.MUTE),
            onKey = onKey,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        Box(
            Modifier
                .width(1.dp)
                .height(22.dp)
                .background(Line),
        )
        DockSlot(
            glyph = Glyph.Source,
            label = "Источник",
            items = listOf(
                "Источник сигнала" to RemoteKey.SOURCE,
                "HDMI" to RemoteKey.HDMI,
            ),
            onKey = onKey,
            modifier = Modifier.weight(1.15f).fillMaxHeight(),
        )
    }
}

@Composable
private fun DockSlot(
    glyph: Glyph,
    label: String,
    items: List<Pair<String, RemoteKey>>,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Pressable(
            onPress = { open = true },
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(0.dp),
            brush = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
            border = null,
            description = label,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlyphIcon(glyph, Ink, Modifier.size(18.dp))
                Text(label, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                GlyphIcon(Glyph.ChevronDown, Muted, Modifier.size(12.dp))
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = Color(0xFF252A38),
        ) {
            items.forEach { (name, key) ->
                DropdownMenuItem(
                    text = { Text(name, color = Ink, fontSize = 15.sp) },
                    onClick = {
                        open = false
                        onKey(key)
                    },
                )
            }
        }
    }
}

@Composable
private fun PowerButton(size: Dp, onPress: () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Halo(Modifier.size(size + 8.dp))
        Pressable(
            onPress = onPress,
            modifier = Modifier.size(size * 0.86f),
            shape = CircleShape,
            brush = Brush.radialGradient(listOf(Color(0xFF2A1A22), Color(0xFF161922))),
            border = Brush.linearGradient(listOf(PowerRed.copy(alpha = 0.25f), PowerRed.copy(alpha = 0.85f))),
            description = "Питание",
        ) {
            GlyphIcon(Glyph.Power, PowerRed, Modifier.size(24.dp))
        }
    }
}

@Composable
private fun ColorOrb(size: Dp, onKey: (RemoteKey) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = listOf(
        "Красный" to RemoteKey.RED,
        "Зелёный" to RemoteKey.GREEN,
        "Жёлтый" to RemoteKey.YELLOW,
        "Синий" to RemoteKey.BLUE,
    )
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Halo(Modifier.size(size + 8.dp))
        Pressable(
            onPress = { open = true },
            modifier = Modifier.size(size * 0.86f),
            shape = CircleShape,
            description = "Цветные кнопки",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(PowerRed, Live, Amber, BlueKey).forEach { color ->
                    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                }
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = Color(0xFF252A38),
        ) {
            colors.forEach { (name, key) ->
                DropdownMenuItem(
                    text = { Text(name, color = Ink) },
                    onClick = {
                        open = false
                        onKey(key)
                    },
                )
            }
        }
    }
}

@Composable
private fun RoundLabel(label: String, modifier: Modifier, onPress: () -> Unit) {
    Pressable(
        onPress = onPress,
        modifier = modifier,
        shape = CircleShape,
        description = "Цифры",
    ) {
        Text(label, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun RoundIcon(
    glyph: Glyph,
    label: String,
    key: RemoteKey,
    size: Dp,
    onKey: (RemoteKey) -> Unit,
) {
    Pressable(
        onPress = { onKey(key) },
        modifier = Modifier.size(size),
        shape = CircleShape,
        description = label,
    ) {
        GlyphIcon(glyph, Ink, Modifier.size(size * 0.42f))
    }
}

@Composable
private fun Halo(modifier: Modifier) {
    Canvas(modifier) {
        val disc = size.minDimension * 0.34f
        val c = center
        for (i in 1..7) {
            drawCircle(
                color = Accent.copy(alpha = 0.055f * (8 - i)),
                radius = disc + i * 4.dp.toPx(),
                center = c,
                style = Stroke(width = (8 - i).coerceAtLeast(2).dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun Joypad(
    pad: Dp,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onOk: () -> Unit,
) {
    Box(Modifier.size(pad), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val disc = size.minDimension / 2f - 4.dp.toPx()
            val c = center
            for (i in 1..8) {
                drawCircle(
                    color = Accent.copy(alpha = 0.05f * (9 - i)),
                    radius = disc + i * 3.4.dp.toPx(),
                    center = c,
                    style = Stroke(width = (11 - i).coerceAtLeast(2).dp.toPx(), cap = StrokeCap.Round),
                )
            }
            drawCircle(
                color = Accent,
                radius = disc - 1.dp.toPx(),
                center = c,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = Color.White.copy(alpha = 0.55f),
                startAngle = 40f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(c.x - disc + 1.dp.toPx(), c.y - disc + 1.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(disc * 2 - 2.dp.toPx(), disc * 2 - 2.dp.toPx()),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .padding(7.dp)
                .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black.copy(alpha = 0.45f))
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF232A3A), Color(0xFF121722))))
                .border(1.dp, Color(0xFF2C3548), CircleShape),
        )
        PadZone("Вверх", true, Modifier.align(Alignment.TopCenter).fillMaxWidth(0.42f).fillMaxHeight(0.30f), onUp) {
            GlyphIcon(Glyph.ChevronUp, Ink, Modifier.size(22.dp))
        }
        PadZone("Вниз", true, Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.42f).fillMaxHeight(0.30f), onDown) {
            GlyphIcon(Glyph.ChevronDown, Ink, Modifier.size(22.dp))
        }
        PadZone("Влево", true, Modifier.align(Alignment.CenterStart).fillMaxWidth(0.30f).fillMaxHeight(0.42f), onLeft) {
            ChevronSide(left = true)
        }
        PadZone("Вправо", true, Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.30f).fillMaxHeight(0.42f), onRight) {
            ChevronSide(left = false)
        }
        val ok = (pad * 0.34f).coerceIn(32.dp, 96.dp)
        Pressable(
            onPress = onOk,
            modifier = Modifier.size(ok),
            shape = CircleShape,
            brush = Brush.radialGradient(listOf(Color(0xFF2C3344), Color(0xFF1A1F2C))),
            border = Brush.linearGradient(listOf(Color(0xFF3A4256), Color(0xFF2A3142))),
            description = "OK",
        ) {
            Text("OK", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ChevronSide(left: Boolean) {
    Canvas(Modifier.size(22.dp)) {
        val s = size.minDimension
        val stroke = Stroke(width = s * 0.09f, cap = StrokeCap.Round)
        val tip = if (left) 0.28f else 0.72f
        val tail = if (left) 0.70f else 0.30f
        drawLine(Ink, Offset(s * tail, s * 0.22f), Offset(s * tip, s * 0.50f), stroke.width, StrokeCap.Round)
        drawLine(Ink, Offset(s * tip, s * 0.50f), Offset(s * tail, s * 0.78f), stroke.width, StrokeCap.Round)
    }
}

@Composable
private fun PadZone(
    label: String,
    repeat: Boolean,
    modifier: Modifier,
    onPress: () -> Unit,
    icon: @Composable BoxScope.() -> Unit,
) {
    Pressable(
        onPress = onPress,
        modifier = modifier,
        repeat = repeat,
        shape = RoundedCornerShape(20.dp),
        brush = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
        border = null,
        description = label,
        content = icon,
    )
}

@Composable
private fun Rocker(
    title: String,
    up: RemoteKey,
    middle: RemoteKey,
    down: RemoteKey,
    middleGlyph: Glyph?,
    onKey: (RemoteKey) -> Unit,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(FaceBrush)
                .border(1.dp, Line, RoundedCornerShape(28.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RockerKey(up, onKey, Modifier.fillMaxWidth().weight(1f)) {
                GlyphIcon(
                    if (up == RemoteKey.CH_UP) Glyph.ChevronUp else Glyph.Plus,
                    Ink,
                    Modifier.size(20.dp),
                )
            }
            RockerKey(middle, onKey, Modifier.fillMaxWidth().weight(0.85f)) {
                if (middleGlyph != null) {
                    GlyphIcon(middleGlyph, Muted, Modifier.size(22.dp))
                } else {
                    Text("P", color = Muted, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            }
            RockerKey(down, onKey, Modifier.fillMaxWidth().weight(1f)) {
                if (down == RemoteKey.CH_DOWN) {
                    GlyphIcon(Glyph.ChevronDown, Ink, Modifier.size(20.dp))
                } else {
                    GlyphIcon(Glyph.Minus, Ink, Modifier.size(20.dp))
                }
            }
        }
        Text(title, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun RockerKey(
    key: RemoteKey,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val label = when (key) {
        RemoteKey.VOL_UP -> "Громче"
        RemoteKey.VOL_DOWN -> "Тише"
        RemoteKey.MUTE -> "Без звука"
        RemoteKey.CH_UP -> "Канал вверх"
        RemoteKey.CH_DOWN -> "Канал вниз"
        RemoteKey.PRE_CH -> "Предыдущий канал"
        else -> key.name
    }
    Pressable(
        onPress = { onKey(key) },
        modifier = modifier,
        repeat = key.repeat,
        shape = RoundedCornerShape(0.dp),
        brush = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
        border = null,
        description = label,
        content = content,
    )
}

@Composable
private fun ColorChip(
    label: String,
    color: Color,
    key: RemoteKey,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier,
) {
    Pressable(
        onPress = { onKey(key) },
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        description = label,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Text(label, color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NavChip(
    glyph: Glyph,
    label: String,
    key: RemoteKey,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier,
) {
    Pressable(
        onPress = { onKey(key) },
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        description = label,
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GlyphIcon(glyph, Ink, Modifier.size(16.dp))
            Text(label, color = Ink, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun Pressable(
    onPress: () -> Unit,
    modifier: Modifier,
    repeat: Boolean = false,
    shape: Shape = RoundedCornerShape(18.dp),
    brush: Brush = FaceBrush,
    border: Brush? = Brush.linearGradient(listOf(Color(0xFF3A4154), Line)),
    description: String,
    content: @Composable BoxScope.() -> Unit,
) {
    var down by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (down) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "scale",
    )
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val current = rememberUpdatedState(onPress)
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(brush)
            .then(
                if (border != null) Modifier.border(1.dp, border, shape) else Modifier,
            )
            .pointerInput(repeat) {
                // A tap detector treats a long press as finished after about half a second,
                // while the finger is still down. Volume, channels and arrows must keep
                // firing until the finger actually lifts.
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    first.consume()
                    down = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    current.value()
                    val job = if (repeat) {
                        scope.launch {
                            delay(280)
                            while (isActive) {
                                current.value()
                                delay(150)
                            }
                        }
                    } else {
                        null
                    }
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        job?.cancel()
                        down = false
                    }
                }
            }
            .semantics { role = Role.Button; contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (down) {
            Box(Modifier.matchParentSize().background(Ink.copy(alpha = 0.07f)))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NumberSheet(onKey: (RemoteKey) -> Unit, onClose: () -> Unit) {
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
        onDismissRequest = onClose,
        containerColor = SheetBg,
        contentColor = Ink,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Цифры", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            digits.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, key) ->
                        SheetKey(label, { onKey(key) }, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetKey("0", { onKey(RemoteKey.NUM_0) }, Modifier.weight(1f).fillMaxHeight())
                SheetKey("Ок", { onKey(RemoteKey.ENTER) }, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetKey("Источник", { onKey(RemoteKey.SOURCE) }, Modifier.weight(1f).fillMaxHeight())
                SheetKey("HDMI", { onKey(RemoteKey.HDMI) }, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetKey("Меню", { onKey(RemoteKey.MENU) }, Modifier.weight(1f).fillMaxHeight())
                SheetKey("Выход", { onKey(RemoteKey.EXIT) }, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyboardSheet(error: String?, onSend: (String) -> Unit, onClose: () -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = SheetBg,
        contentColor = Ink,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Клавиатура", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Текст уходит на телевизор по Wi-Fi.",
                color = Muted,
                fontSize = 14.sp,
            )
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                placeholder = { Text("Буквы", color = Muted) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    onSend(value)
                    keyboard?.hide()
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ink,
                    unfocusedTextColor = Ink,
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = Line,
                    cursorColor = Accent,
                ),
            )
            Button(
                onClick = {
                    onSend(value)
                    keyboard?.hide()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White),
            ) {
                Text("Ввод")
            }
            if (!error.isNullOrBlank()) {
                Text(error, color = PowerRed, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun SheetKey(label: String, onPress: () -> Unit, modifier: Modifier) {
    Pressable(
        onPress = onPress,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        description = label,
    ) {
        Text(
            label,
            color = Ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}
