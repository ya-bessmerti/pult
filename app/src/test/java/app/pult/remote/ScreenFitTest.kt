package app.pult.remote

import androidx.compose.ui.unit.dp
import app.pult.remote.ui.screenFit
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenFitTest {
    @Test
    fun fourThroughSevenInchScreensFitBothRemotes() {
        val screens = listOf(
            "4" to (320.dp to 480.dp),
            "5" to (360.dp to 640.dp),
            "6" to (411.dp to 800.dp),
            "7" to (600.dp to 960.dp),
        )
        for ((inch, size) in screens) {
            val (width, height) = size
            for (hyundai in listOf(false, true)) {
                val fit = screenFit(width, height, hyundai)
                val brand = if (hyundai) "Hyundai" else "Samsung"
                assertTrue(
                    "$inch\" $brand is ${fit.usedHeight(hyundai)} tall on $height",
                    fit.usedHeight(hyundai) <= height + 0.5.dp,
                )
                assertTrue(
                    "$inch\" $brand rockers are wider than the screen",
                    fit.rockerW * 2 + fit.cluster <= width - fit.side * 2 + 0.5.dp,
                )
                assertTrue("$inch\" $brand pad is wider than the screen", fit.pad <= width - fit.side * 2 + 0.5.dp)
                assertTrue("$inch\" $brand pad collapsed", fit.pad >= 64.dp)
                assertTrue("$inch\" $brand rocker collapsed", fit.rockerH >= 36.dp)
            }
        }
    }
}
