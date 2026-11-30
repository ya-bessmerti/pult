package app.pult.remote

import androidx.compose.ui.unit.dp
import app.pult.remote.ui.screenFit
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenFitTest {
    @Test
    fun phonesFromFourToSevenInchesKeepTheRemoteUsable() {
        val screens = listOf(
            "4" to (320.dp to 480.dp),
            "4.5" to (360.dp to 640.dp),
            "5" to (360.dp to 640.dp),
            "5.5" to (360.dp to 720.dp),
            "6" to (411.dp to 800.dp),
            "6.5" to (412.dp to 892.dp),
            "6.7" to (412.dp to 915.dp),
            "iqoo" to (445.dp to 900.dp),
            "7" to (600.dp to 960.dp),
        )
        for ((inch, size) in screens) {
            val (width, height) = size
            for (hyundai in listOf(false, true)) {
                val fit = screenFit(width, height, hyundai)
                val brand = if (hyundai) "Hyundai" else "Samsung"
                val where = "$inch\" $brand"
                assertTrue("$where runs into the screen edge", fit.side >= 16.dp)
                assertTrue("$where content is wider than the screen", fit.content <= width - fit.side * 2 + 0.5.dp)
                assertTrue("$where column is stretched", fit.content <= 392.5.dp)
                assertTrue("$where pad covers the flanks", fit.pad + 112.dp <= fit.content + 0.5.dp)
                assertTrue("$where pad collapsed", fit.pad >= 150.dp)
                assertTrue("$where rocker collapsed", fit.rockerH >= 140.dp)
                assertTrue("$where header is under 48", fit.headerH >= 48.dp)
                assertTrue("$where power is under 48", fit.powerH >= 48.dp)
                assertTrue("$where icons are under 48", fit.iconH >= 48.dp)
                assertTrue("$where rockers overflow", fit.rockerW * 2 + fit.cluster <= fit.content + 0.5.dp)
                if (!fit.scroll) {
                    assertTrue(
                        "$where is ${fit.usedHeight(hyundai)} on $height",
                        fit.usedHeight(hyundai) <= height + 0.5.dp,
                    )
                }
            }
        }
    }
}
