package app.pult.remote

import app.pult.remote.update.AppUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateTest {
    @Test
    fun readsTheReleaseFromThisRepository() {
        val release = AppUpdate.parse(
            """{"versionCode":3,"versionName":"1.2","apk":"Pult.apk","notes":"Каналы"}""",
        )
        assertEquals(3, release?.versionCode)
        assertEquals("1.2", release?.versionName)
        assertEquals(
            "https://raw.githubusercontent.com/ya-bessmerti/pult/main/dist/Pult.apk",
            release?.apkUrl,
        )
        assertEquals("Каналы", release?.notes)
    }

    @Test
    fun rejectsAnAddressOutsideTheRepository() {
        assertNull(
            AppUpdate.parse(
                """{"versionCode":3,"apk":"https://files.example/Pult.apk"}""",
            ),
        )
        assertFalse(AppUpdate.allowed("http://raw.githubusercontent.com/ya-bessmerti/pult/main/dist/Pult.apk"))
        assertFalse(AppUpdate.allowed("https://example.com/Pult.apk"))
    }
}
