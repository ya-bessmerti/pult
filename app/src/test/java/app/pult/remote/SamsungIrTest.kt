package app.pult.remote

import app.pult.remote.protocol.Commands
import app.pult.remote.protocol.HyundaiKey
import app.pult.remote.protocol.Ipv4
import app.pult.remote.protocol.IrStyle
import app.pult.remote.protocol.RemoteKey
import app.pult.remote.protocol.SamsungIr
import app.pult.remote.tv.WakeOnLan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SamsungIrTest {
    @Test
    fun powerFrameUsesSamsungHeaderAndRoundTrips() {
        val pattern = SamsungIr.pattern(RemoteKey.POWER.ir, IrStyle.SAMSUNG)
        assertEquals(67, pattern.size)
        assertEquals(4_500, pattern[0])
        assertEquals(4_500, pattern[1])
        assertEquals(560, pattern[2])
        assertEquals(1_690, pattern[3])
        assertEquals(RemoteKey.POWER.ir, SamsungIr.decode(pattern))
    }

    @Test
    fun hyundaiPowerUsesNecHeaderAndRoundTrips() {
        val pattern = SamsungIr.pattern(HyundaiKey.POWER.ir, IrStyle.NEC)
        assertEquals(9_000, pattern[0])
        assertEquals(4_500, pattern[1])
        assertEquals(HyundaiKey.POWER.ir, SamsungIr.decode(pattern))
        assertTrue(HyundaiKey.VOL_UP.repeat)
        assertFalse(HyundaiKey.MUTE.repeat)
    }

    @Test
    fun necHeaderIsTheLongerMark() {
        val pattern = SamsungIr.pattern(RemoteKey.VOL_UP.ir, IrStyle.NEC)
        assertEquals(9_000, pattern[0])
        assertEquals(4_500, pattern[1])
        assertEquals(RemoteKey.VOL_UP.ir, SamsungIr.decode(pattern))
    }

    @Test
    fun repeatedPowerInsertsOneGap() {
        val pattern = SamsungIr.pattern(RemoteKey.POWER.ir, IrStyle.SAMSUNG, frames = 2)
        assertEquals(135, pattern.size)
        assertEquals(28_800, pattern[67])
        assertEquals(RemoteKey.POWER.ir, SamsungIr.decode(pattern))
    }

    @Test
    fun everyKeyKeepsTheSamsungAddress() {
        val codes = RemoteKey.entries.map { it.ir }
        assertEquals(codes.size, codes.toSet().size)
        codes.forEach { code ->
            assertEquals(0xE0E0L, (code ushr 16) and 0xFFFFL)
            assertEquals(code, SamsungIr.decode(SamsungIr.pattern(code, IrStyle.SAMSUNG)))
        }
    }

    @Test
    fun clickCommandNamesTheKey() {
        val json = Commands.click("KEY_VOLUP")
        assertTrue(json.contains("\"Cmd\":\"Click\""))
        assertTrue(json.contains("\"DataOfCmd\":\"KEY_VOLUP\""))
        assertTrue(json.contains("\"TypeOfRemote\":\"SendRemoteKey\""))
    }

    @Test
    fun textCommandCarriesBase64() {
        val json = Commands.text("привет")
        assertTrue(json.contains("\"TypeOfRemote\":\"SendInputString\""))
        assertTrue(json.contains("\"DataOfCmd\":\"base64\""))
        assertFalse(json.contains("привет"))
    }

    @Test
    fun ipv4RejectsGarbage() {
        assertTrue(Ipv4.isValid("192.168.0.10"))
        assertFalse(Ipv4.isValid("192.168.0"))
        assertFalse(Ipv4.isValid("192.168.0.256"))
        assertFalse(Ipv4.isValid("samsung.local"))
    }

    @Test
    fun wakePacketRepeatsTheMac() {
        val packet = WakeOnLan.magic("AA:BB:CC:DD:EE:FF")
        assertNotNull(packet)
        assertEquals(102, packet!!.size)
        assertEquals(0xFF.toByte(), packet[0])
        assertEquals(0xAA.toByte(), packet[6])
        assertEquals(0xFF.toByte(), packet[11])
        assertNull(WakeOnLan.magic("нет"))
    }
}
