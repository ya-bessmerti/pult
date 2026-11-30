package app.pult.remote.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class ScreenFit(
    val side: Dp,
    val gap: Dp,
    val cluster: Dp,
    val tabH: Dp,
    val headerH: Dp,
    val pillH: Dp,
    val powerH: Dp,
    val iconH: Dp,
    val rowH: Dp,
    val dockH: Dp,
    val rockerH: Dp,
    val rockerW: Dp,
    val pad: Dp,
) {
    fun usedHeight(hyundai: Boolean): Dp {
        val bars = if (hyundai) {
            tabH + headerH + powerH + iconH + dockH + gap * 6 + 6.dp
        } else {
            tabH + headerH + pillH + powerH + iconH + rowH + rowH + dockH + gap * 9 + 6.dp
        }
        return bars + pad + rockerH
    }
}

fun screenFit(maxWidth: Dp, maxHeight: Dp, hyundai: Boolean): ScreenFit {
    val span = ((maxHeight - 480.dp) / 480.dp).coerceIn(0f, 1f)
    fun mix(small: Dp, large: Dp): Dp = small + (large - small) * span
    val side = when {
        maxWidth < 340.dp -> 8.dp
        maxWidth < 420.dp -> 12.dp
        maxWidth < 560.dp -> 16.dp
        else -> 22.dp
    }
    val content = (maxWidth - side * 2).coerceAtLeast(0.dp)
    val gap = mix(3.dp, 10.dp)
    val tabH = mix(28.dp, 44.dp)
    val headerH = mix(40.dp, 64.dp)
    val pillH = mix(32.dp, 52.dp)
    val powerH = mix(40.dp, 72.dp)
    val iconH = mix(34.dp, 58.dp)
    val rowH = mix(28.dp, 50.dp)
    val dockH = mix(32.dp, 56.dp)
    val chrome = if (hyundai) {
        tabH + headerH + powerH + iconH + dockH + gap * 6 + 6.dp
    } else {
        tabH + headerH + pillH + powerH + iconH + rowH + rowH + dockH + gap * 9 + 6.dp
    }
    val rest = (maxHeight - chrome).coerceAtLeast(0.dp)
    val padCap = minOf(content * 0.70f, mix(188.dp, 320.dp))
    var pad = minOf(rest * 0.62f, padCap)
    var rocker = (rest - pad).coerceAtLeast(0.dp)
    val rockerCap = mix(108.dp, 210.dp)
    if (rocker > rockerCap && rest > rockerCap) {
        rocker = rockerCap
        pad = minOf(rest - rocker, padCap)
    }
    val used = pad + rocker
    if (used > rest && used > 0.dp) {
        val scale = rest.value / used.value
        pad *= scale
        rocker *= scale
    }
    val cluster = mix(12.dp, 28.dp)
    val rockerW = ((content - cluster) / 2f * 0.82f).coerceIn(72.dp, 168.dp)
    return ScreenFit(
        side = side,
        gap = gap,
        cluster = cluster,
        tabH = tabH,
        headerH = headerH,
        pillH = pillH,
        powerH = powerH,
        iconH = iconH,
        rowH = rowH,
        dockH = dockH,
        rockerH = rocker,
        rockerW = rockerW,
        pad = pad,
    )
}
