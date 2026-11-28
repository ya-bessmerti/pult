package app.pult.remote.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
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
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

private val BodyTop = Color(0xFF34343A)
private val BodyBottom = Color(0xFF121214)
private val KeyFace = Color(0xFF2A2A2E)
private val KeyLine = Color(0xFF4A4A50)
private val Ink = Color(0xFF0B0B0C)
private val Paper = Color(0xFFE6E6EA)
private val Muted = Color(0xFF8E8E94)
private val PowerRed = Color(0xFFE23D3D)

@Composable
fun RemoteScreen(model: RemoteViewModel) {
    val state by model.state.collectAsState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusBar(state, onClick = { model.openSheet(Sheet.Connect) })
            Spacer(Modifier.height(14.dp))
            RemoteBody(
                onKey = model::press,
                onPad = { model.openSheet(Sheet.Pad) },
            )
        }
        when (state.sheet) {
            Sheet.Connect -> ConnectSheet(state, model)
            Sheet.Pad -> PadSheet(state, model)
            null -> Unit
        }
    }
}

@Composable
private fun StatusBar(state: RemoteUi, onClick: () -> Unit) {
    val dot = when {
        state.pendingAllow || state.busy -> Color(0xFFE2B340)
        state.link is Link.Network -> Color(0xFF3DDC84)
        state.link is Link.Infrared -> Color(0xFF7EB6FF)
        state.error != null -> PowerRed
        else -> Muted
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .remotePress(repeat = false, onPress = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics { role = Role.Button; contentDescription = "Связь" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dot),
            )
            Spacer(Modifier.width(8.dp))
            Text(state.status, color = Paper, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("Связь", color = Muted, fontSize = 13.sp)
        }
        if (state.hint.isNotBlank()) {
            Text(
                state.hint,
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp),
            )
        }
        if (state.error != null) {
            Text(
                state.error,
                color = PowerRed,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun RemoteBody(onKey: (RemoteKey) -> Unit, onPad: () -> Unit) {
    Column(
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(42.dp))
            .background(Brush.verticalGradient(listOf(BodyTop, Color(0xFF1C1C20), BodyBottom)))
            .border(1.dp, Color(0xFF3A3A40), RoundedCornerShape(42.dp))
            .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF0A0A0C)),
        )
        Spacer(Modifier.height(16.dp))
        PowerButton(onKey, Modifier.align(Alignment.Start))
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundKey(label = "123", description = "Цифры", onPress = onPad)
            ColorCluster(onKey)
        }
        Spacer(Modifier.height(18.dp))
        DirectionPad(onKey)
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(70.dp)) {
            RoundKey(
                description = "Назад",
                onPress = { onKey(RemoteKey.RETURN) },
                modifier = Modifier.align(Alignment.TopStart),
            ) { ReturnGlyph(Modifier.size(18.dp)) }
            RoundKey(
                description = "Воспроизведение",
                onPress = { onKey(RemoteKey.PLAY) },
                modifier = Modifier.align(Alignment.TopEnd),
            ) { PlayGlyph(Modifier.size(18.dp)) }
            RoundKey(
                description = "Домой",
                onPress = { onKey(RemoteKey.HOME) },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { HomeGlyph(Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(16.dp))
        Rocker(onKey)
        Text(
            "CC/VD",
            color = Color(0xFF6E6E74),
            fontSize = 8.sp,
            letterSpacing = 0.6.sp,
            modifier = Modifier
                .align(Alignment.Start)
                .padding(start = 18.dp, top = 4.dp),
        )
        Spacer(Modifier.height(96.dp))
        Text(
            "SAMSUNG",
            color = Color(0xFF8A8A90),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 3.4.sp,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PowerButton(onKey: (RemoteKey) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .border(1.5.dp, PowerRed, CircleShape)
            .remotePress(repeat = false) { onKey(RemoteKey.POWER) }
            .semantics { role = Role.Button; contentDescription = "Питание" },
        contentAlignment = Alignment.Center,
    ) {
        PowerGlyph(Modifier.size(22.dp), PowerRed)
    }
}

@Composable
private fun RoundKey(
    description: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: @Composable (() -> Unit)? = null,
) {
    Box(
        modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(KeyFace)
            .border(1.dp, KeyLine, CircleShape)
            .remotePress(repeat = false, onPress = onPress)
            .semantics { role = Role.Button; contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) {
            Text(label, color = Paper, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        } else {
            icon?.invoke()
        }
    }
}

@Composable
private fun ColorCluster(onKey: (RemoteKey) -> Unit) {
    val colors = listOf(
        Color(0xFFD64545) to RemoteKey.RED,
        Color(0xFF3CB46A) to RemoteKey.GREEN,
        Color(0xFFE2C14A) to RemoteKey.YELLOW,
        Color(0xFF4C8DFF) to RemoteKey.BLUE,
    )
    val names = listOf("Красная", "Зелёная", "Жёлтая", "Синяя")
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF242428))
            .border(1.dp, KeyLine, RoundedCornerShape(20.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        colors.forEachIndexed { index, (color, key) ->
            Box(
                Modifier
                    .size(26.dp)
                    .remotePress(repeat = false) { onKey(key) }
                    .semantics { role = Role.Button; contentDescription = names[index] },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}

@Composable
private fun DirectionPad(onKey: (RemoteKey) -> Unit) {
    var held by remember { mutableStateOf<RemoteKey?>(null) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val currentKey by rememberUpdatedState(onKey)
    Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { offset ->
                            val key = directionOf(offset, size)
                            if (key != null) {
                                held = key
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                currentKey(key)
                                val job = scope.launch {
                                    delay(420)
                                    while (isActive) {
                                        currentKey(key)
                                        delay(140)
                                    }
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    job.cancel()
                                    if (held == key) held = null
                                }
                            }
                        },
                    )
                },
        ) {
            drawCircle(KeyFace)
            drawCircle(color = KeyLine, style = Stroke(width = 1.5.dp.toPx()))
            val c = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.36f
            val spots = listOf(
                RemoteKey.UP to Offset(0f, -radius),
                RemoteKey.RIGHT to Offset(radius, 0f),
                RemoteKey.DOWN to Offset(0f, radius),
                RemoteKey.LEFT to Offset(-radius, 0f),
            )
            val rotations = mapOf(
                RemoteKey.UP to 0f,
                RemoteKey.RIGHT to 90f,
                RemoteKey.DOWN to 180f,
                RemoteKey.LEFT to 270f,
            )
            spots.forEach { (key, delta) ->
                val color = if (held == key) Paper else Paper.copy(alpha = 0.45f)
                arrow(c + delta, rotations.getValue(key), color)
            }
        }
        Box(
            Modifier
                .size(74.dp)
                .clip(CircleShape)
                .background(Color(0xFF161618))
                .border(1.dp, Color(0xFF3A3A40), CircleShape)
                .remotePress(repeat = false) { onKey(RemoteKey.ENTER) }
                .semantics { role = Role.Button; contentDescription = "Ок" },
        )
    }
}

private fun directionOf(offset: Offset, size: IntSize): RemoteKey? {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val dx = offset.x - cx
    val dy = offset.y - cy
    val dist = hypot(dx, dy)
    val outer = min(size.width, size.height) / 2f
    if (dist > outer || dist < outer * 0.42f) return null
    val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
    return when {
        deg >= -45 && deg < 45 -> RemoteKey.RIGHT
        deg >= 45 && deg < 135 -> RemoteKey.DOWN
        deg >= -135 && deg < -45 -> RemoteKey.UP
        else -> RemoteKey.LEFT
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.arrow(
    center: Offset,
    rotation: Float,
    color: Color,
) {
    val arm = 7.dp.toPx()
    rotate(rotation, center) {
        drawLine(
            color,
            Offset(center.x - arm, center.y + arm * 0.45f),
            Offset(center.x, center.y - arm * 0.55f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color,
            Offset(center.x + arm, center.y + arm * 0.45f),
            Offset(center.x, center.y - arm * 0.55f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun Rocker(onKey: (RemoteKey) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(118.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF232328)),
    ) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            RockerEnd("Громче", "+", RemoteKey.VOL_UP, onKey, Modifier.weight(1f))
            RockerEnd("Канал выше", "⌃", RemoteKey.CH_UP, onKey, Modifier.weight(1f))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .remotePress(repeat = false) { onKey(RemoteKey.MUTE) }
                .semantics { role = Role.Button; contentDescription = "Без звука" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF0A0A0C)),
            )
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            RockerEnd("Тише", "–", RemoteKey.VOL_DOWN, onKey, Modifier.weight(1f))
            RockerEnd("Канал ниже", "⌄", RemoteKey.CH_DOWN, onKey, Modifier.weight(1f))
        }
    }
}

@Composable
private fun RockerEnd(
    description: String,
    glyph: String,
    key: RemoteKey,
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            .remotePress(repeat = key.repeat) { onKey(key) }
            .semantics { role = Role.Button; contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, color = Paper.copy(alpha = 0.9f), fontSize = 18.sp)
    }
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

@Composable
private fun PowerGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.1f
        val radius = size.minDimension * 0.34f
        drawArc(
            color = color,
            startAngle = 130f,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawLine(
            color,
            Offset(center.x, center.y - radius - stroke),
            Offset(center.x, center.y - radius * 0.15f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ReturnGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val color = Paper
        val stroke = 1.7.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.72f, size.height * 0.34f)
            lineTo(size.width * 0.34f, size.height * 0.34f)
            lineTo(size.width * 0.34f, size.height * 0.68f)
            lineTo(size.width * 0.62f, size.height * 0.68f)
        }
        drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
        val head = Path().apply {
            moveTo(size.width * 0.48f, size.height * 0.18f)
            lineTo(size.width * 0.22f, size.height * 0.34f)
            lineTo(size.width * 0.48f, size.height * 0.50f)
        }
        drawPath(head, color, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun HomeGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val color = Paper
        val stroke = 1.7.dp.toPx()
        val roof = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.48f)
            lineTo(size.width * 0.50f, size.height * 0.18f)
            lineTo(size.width * 0.84f, size.height * 0.48f)
        }
        drawPath(roof, color, style = Stroke(stroke, cap = StrokeCap.Round))
        drawLine(
            color,
            Offset(size.width * 0.28f, size.height * 0.46f),
            Offset(size.width * 0.28f, size.height * 0.80f),
            stroke,
            StrokeCap.Round,
        )
        drawLine(
            color,
            Offset(size.width * 0.28f, size.height * 0.80f),
            Offset(size.width * 0.72f, size.height * 0.80f),
            stroke,
            StrokeCap.Round,
        )
        drawLine(
            color,
            Offset(size.width * 0.72f, size.height * 0.80f),
            Offset(size.width * 0.72f, size.height * 0.46f),
            stroke,
            StrokeCap.Round,
        )
    }
}

@Composable
private fun PlayGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val color = Paper
        val triangle = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.18f)
            lineTo(size.width * 0.12f, size.height * 0.82f)
            lineTo(size.width * 0.46f, size.height * 0.50f)
            close()
        }
        drawPath(triangle, color)
        drawRoundRect(
            color,
            topLeft = Offset(size.width * 0.58f, size.height * 0.18f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.12f, size.height * 0.64f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f),
        )
        drawRoundRect(
            color,
            topLeft = Offset(size.width * 0.78f, size.height * 0.18f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.12f, size.height * 0.64f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f),
        )
    }
}
