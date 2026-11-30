package app.pult.remote.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class ScreenFit(
    val side: Dp,
    val content: Dp,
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
    val padTop: Dp,
    val padBottom: Dp,
    val scroll: Boolean,
) {
    fun usedHeight(hyundai: Boolean): Dp {
        val blocks = if (hyundai) {
            tabH + headerH + powerH + pad + iconH + rockerH + dockH
        } else {
            tabH + headerH + pillH + powerH + pad + iconH + rockerH + rowH + rowH + dockH
        }
        val gaps = if (hyundai) 6 else 9
        return blocks + gap * gaps + padTop + padBottom
    }
}

private data class Rhythm(
    val tabH: Dp,
    val headerH: Dp,
    val pillH: Dp,
    val powerH: Dp,
    val iconH: Dp,
    val rowH: Dp,
    val dockH: Dp,
    val pad: Dp,
    val rockerH: Dp,
    val gap: Dp,
    val vPad: Dp,
    val cluster: Dp,
) {
    fun used(hyundai: Boolean): Dp {
        val blocks = if (hyundai) {
            tabH + headerH + powerH + pad + iconH + rockerH + dockH
        } else {
            tabH + headerH + pillH + powerH + pad + iconH + rockerH + rowH + rowH + dockH
        }
        val gaps = if (hyundai) 6 else 9
        return blocks + gap * gaps + vPad
    }

    fun toward(other: Rhythm, t: Float) = Rhythm(
        tabH = lerp(tabH, other.tabH, t),
        headerH = lerp(headerH, other.headerH, t),
        pillH = lerp(pillH, other.pillH, t),
        powerH = lerp(powerH, other.powerH, t),
        iconH = lerp(iconH, other.iconH, t),
        rowH = lerp(rowH, other.rowH, t),
        dockH = lerp(dockH, other.dockH, t),
        pad = lerp(pad, other.pad, t),
        rockerH = lerp(rockerH, other.rockerH, t),
        gap = lerp(gap, other.gap, t),
        vPad = lerp(vPad, other.vPad, t),
        cluster = lerp(cluster, other.cluster, t),
    )
}

private fun lerp(start: Dp, end: Dp, t: Float): Dp = start + (end - start) * t

fun screenFit(maxWidth: Dp, maxHeight: Dp, hyundai: Boolean): ScreenFit {
    val sideFloor = if (maxWidth < 360.dp) 16.dp else 20.dp
    val content = (maxWidth - sideFloor * 2).coerceAtMost(392.dp).coerceAtLeast(0.dp)
    val side = if (maxWidth > content) (maxWidth - content) / 2 else 0.dp
    val flank = 56.dp
    val padRoom = (content - flank * 2).coerceAtLeast(128.dp)
    fun capPad(value: Dp) = value.coerceAtMost(padRoom).coerceAtLeast(0.dp)

    val compact = Rhythm(
        tabH = 36.dp,
        headerH = 52.dp,
        pillH = 46.dp,
        powerH = 48.dp,
        iconH = 48.dp,
        rowH = 46.dp,
        dockH = 48.dp,
        pad = capPad(168.dp),
        rockerH = 148.dp,
        gap = 6.dp,
        vPad = 16.dp,
        cluster = 20.dp,
    )
    val airy = Rhythm(
        tabH = 44.dp,
        headerH = 60.dp,
        pillH = 52.dp,
        powerH = 60.dp,
        iconH = 56.dp,
        rowH = 52.dp,
        dockH = 54.dp,
        pad = capPad((content * 0.68f).coerceIn(200.dp, 264.dp)),
        rockerH = 180.dp,
        gap = 14.dp,
        vPad = 36.dp,
        cluster = 36.dp,
    )

    var low = 0f
    var high = 1f
    var scale = 0f
    repeat(14) {
        val mid = (low + high) / 2f
        if (compact.toward(airy, mid).used(hyundai) <= maxHeight) {
            scale = mid
            low = mid
        } else {
            high = mid
        }
    }
    var rhythm = compact.toward(airy, scale)
    if (rhythm.used(hyundai) <= maxHeight) {
        val gaps = if (hyundai) 6 else 9
        val gapRoom = (16.dp - rhythm.gap).coerceAtLeast(0.dp)
        val gapAdd = minOf(gapRoom, (maxHeight - rhythm.used(hyundai)) / gaps)
        rhythm = rhythm.copy(gap = rhythm.gap + gapAdd)
        val padAdd = minOf(
            (capPad(264.dp) - rhythm.pad).coerceAtLeast(0.dp),
            (maxHeight - rhythm.used(hyundai)).coerceAtLeast(0.dp),
        )
        rhythm = rhythm.copy(pad = rhythm.pad + padAdd)
        val vAdd = minOf(
            (44.dp - rhythm.vPad).coerceAtLeast(0.dp),
            (maxHeight - rhythm.used(hyundai)).coerceAtLeast(0.dp),
        )
        rhythm = rhythm.copy(vPad = rhythm.vPad + vAdd)
    }
    val padTop = rhythm.vPad * 0.4f
    val padBottom = rhythm.vPad - padTop
    var cluster = rhythm.cluster.coerceAtMost((content * 0.16f).coerceAtLeast(12.dp))
    var rockerW = ((content - cluster) / 2f).coerceAtMost(148.dp)
    if (rockerW * 2 + cluster > content && content > cluster) {
        rockerW = (content - cluster) / 2f
    }
    if (rockerW < 96.dp && content > 220.dp) {
        cluster = (content - 96.dp * 2).coerceAtLeast(12.dp)
        rockerW = (content - cluster) / 2f
    }
    val used = rhythm.used(hyundai)
    return ScreenFit(
        side = side,
        content = content,
        gap = rhythm.gap,
        cluster = cluster,
        tabH = rhythm.tabH,
        headerH = rhythm.headerH,
        pillH = rhythm.pillH,
        powerH = rhythm.powerH,
        iconH = rhythm.iconH,
        rowH = rhythm.rowH,
        dockH = rhythm.dockH,
        rockerH = rhythm.rockerH,
        rockerW = rockerW.coerceAtLeast(0.dp),
        pad = rhythm.pad,
        padTop = padTop,
        padBottom = padBottom,
        scroll = used > maxHeight + 0.5.dp,
    )
}
