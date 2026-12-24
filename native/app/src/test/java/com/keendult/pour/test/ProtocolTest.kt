package com.keendult.pour.test

import com.keendult.pour.test.scale.Gatt
import com.keendult.pour.test.scale.scaleLabel
import com.keendult.pour.test.scale.surelyScale
import com.keendult.pour.test.scale.Kind
import com.keendult.pour.test.scale.Protocol
import com.keendult.pour.test.scale.looksLikeScale
import com.keendult.pour.test.scale.uuid16
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [36], application = QuietApp::class)
class ProtocolTest {
    private fun hex(s: String) = s.trim().split(" ").map { it.toInt(16).toByte() }.toByteArray()
    private fun w(k: Kind, s: String) = Protocol.parse(k, hex(s)).weight

    /** 2026-12-21 펠리시타 아크 실제 기록 */
    @Test fun felicita() {
        assertEquals(55.9, w(Kind.FELICITA, "01 02 2b 30 30 35 35 39 30 20 67 43 eb 4d 22 9f 0d 0a")!!, 1e-9)
        assertEquals(-0.1, w(Kind.FELICITA, "01 02 2d 30 30 30 30 31 30 20 67 43 f4 2e 22 9f 0d 0a")!!, 1e-9)
        assertEquals(0.0, w(Kind.FELICITA, "01 02 2b 30 30 30 30 30 30 20")!!, 1e-9)
        assertNull(w(Kind.FELICITA, "67 43 e3 4f 22 9f 0d 0a"))
    }

    private fun tm(v: Int) = Protocol.timemore(3, 1, v shr 24 and 255, v shr 16 and 255, v shr 8 and 255, v and 255, 0, 0, 0, 0)

    @Test fun timemoreUsesNewestOfJoinedFrames() {
        assertEquals(12.3, Protocol.parse(Kind.TIMEMORE, tm(123)).weight!!, 1e-9)
        assertEquals(-4.5, Protocol.parse(Kind.TIMEMORE, tm(-45)).weight!!, 1e-9)
        assertEquals(20.0, Protocol.parse(Kind.TIMEMORE, tm(123) + tm(200)).weight!!, 1e-9)
        assertEquals(88, Protocol.parse(Kind.TIMEMORE, Protocol.timemore(2, 5, 0, 88)).battery)
    }

    @Test fun bookooChecksumAndSign() {
        val b = ByteArray(20); b[0] = 3; b[1] = 0x0B; b[6] = 45; b[8] = 0x04; b[9] = 0xD2.toByte(); b[13] = 77
        b[19] = b.take(19).fold(0) { a, x -> a xor x.toInt() }.toByte()
        val r = Protocol.parse(Kind.BOOKOO, b)
        assertEquals(-12.34, r.weight!!, 1e-9); assertEquals(77, r.battery)
        b[9] = 0; assertNull(Protocol.parse(Kind.BOOKOO, b).weight)
    }

    @Test fun othersMatchWeb() {
        assertEquals(15.0, Protocol.parse(Kind.DIFLUID, Protocol.difluidCmd(3, 0, 0, 0, 0, 150)).weight!!, 1e-9)
        assertEquals(18.2, w(Kind.ACAIA, "ef dd 0c 08 05 b6 00 00 00 01 00 00 00")!!, 1e-9)
        assertEquals(-18.2, w(Kind.ACAIA, "ef dd 0c 08 05 b6 00 00 00 01 02 00 00")!!, 1e-9)
        assertEquals(-1.0, w(Kind.DECENT, "03 ce ff f6 00 00 00")!!, 1e-9)
        assertEquals(10.0, w(Kind.JIMMY, "00 00 00 00 64 00 00")!!, 1e-9)
        assertEquals(12.5, w(Kind.TIMEMORE, "aa 09 41 00 00 00 00 7d 00 00")!!, 1e-9)
        assertEquals(-1.0, w(Kind.TIMEMORE, "fa 01 00 10 00 64")!!, 1e-9)
        for (k in Kind.entries) for (n in 0..4) Protocol.parse(k, ByteArray(n))   // 짧은 신호에 죽지 않음
    }

    /** 공개된 규격의 예: 01 02 00 80 00 03 E8 = +100.0g */
    @Test fun mantaBrew() {
        assertEquals(100.0, w(Kind.MANTA, "01 02 00 80 00 03 e8")!!, 1e-9)
        assertEquals(-100.0, w(Kind.MANTA, "01 02 00 90 00 03 e8")!!, 1e-9)
        assertNull(w(Kind.MANTA, "03 ce 00 80 00 03 e8"))
        assertArrayEquals(hex("02"), Protocol.tare(Kind.MANTA, "MantaBrew")[0])
        assertTrue(looksLikeScale("WeighMaster", emptyList())); assertTrue(looksLikeScale("MantaBrew ECS-02", emptyList()))
    }

    /** 웹이 실제로 보내는 바이트: DF DF 03 00 00 C1 */
    @Test fun commandsMatchWeb() {
        assertArrayEquals(hex("df df 03 00 00 c1"), Protocol.difluidCmd(3, 0))
        assertArrayEquals(hex("03 0a 01 00 00 08"), Protocol.tare(Kind.BOOKOO, "Bookoo")[0])
        assertTrue(Protocol.tare(Kind.TIMEMORE, "Varia").isEmpty())
        assertEquals(2, Protocol.tare(Kind.JIMMY, "Jimmy").size)
    }

    /** 제타 앱의 시험 신호 216개: 원본 코드(esp-arduino-ble-scales)와 무게가 같아야 함 */
    @Test fun sameAsZeta() {
        val all = org.json.JSONArray(javaClass.getResource("/scale-vectors.json")!!.readText()); var n = 0
        for (i in 0 until all.length()) {
            val v = all.getJSONObject(i); val name = v.getString("name"); val fs = v.getJSONArray("frames")
            val k = when { "UMBRA" in name -> Kind.UMBRA; name == "Timemore Scale" -> Kind.DUO; "ECLAIR" in name -> Kind.ECLAIR; "Bru" in name -> Kind.WEIGHMYBRU; "black" in name -> Kind.MYSCALE; "BOOKOO" in name -> Kind.BOOKOO
                "LUNAR" in name || "PYXIS" in name -> Kind.ACAIA; "FELICITA" in name -> Kind.FELICITA; "Micro" in name -> Kind.DIFLUID; "Decent" in name || "Espressi" in name -> Kind.DECENT; else -> Kind.TIMEMORE }
            for (j in 0 until fs.length()) {
                val f = fs.getJSONObject(j); if (k == Kind.ECLAIR && f.getString("c").startsWith("4f9a")) continue   // 배터리 통로는 안 씀
                val b = f.getString("hex").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                if (name == "CFS-9002") { b[0] = 0xAA.toByte(); b[1] = 9; b[2] = 0x41 }   // 시험 신호는 머리말이 무작위. 실제 저울의 머리말로
                val ex = f.getJSONArray("expect"); val want = (0 until ex.length()).map { ex.getJSONObject(it) }.lastOrNull { it.has("g") }?.getDouble("g")
                val got = Protocol.parse(k, b).weight
                if (want == null || kotlin.math.abs(want) >= 10000) assertNull("$name $j", got) else { assertEquals("$name $j", want, got ?: Double.NaN, 0.0011); n++ }
            }
        }
        assertTrue("$n", n > 150)
    }

    @Test fun newScales() {
        assertEquals(12.5, w(Kind.WEIGHMYBRU, "00 00 48 41")!!, 1e-6)
        assertArrayEquals(hex("ef dd 0b 2d 2d 2d 2d 2d 2d 2d 2d 2d 2d 2d 2d 2d 2d 2d 68 3b"), Protocol.hello(Kind.UMBRA)[0])
        assertTrue(Protocol.tare(Kind.MYSCALE, "MyScale").isEmpty()); assertArrayEquals(hex("03 0a 01 01 00 09"), Protocol.tare(Kind.WEIGHMYBRU, "")[0])
        assertEquals("Eureka", scaleLabel("LSJ-001", Kind.TIMEMORE))
        for (u in listOf(Gatt.DUO, Gatt.BRU, Gatt.MYSCALE, Gatt.UMBRA)) assertFalse("다른 기기도 쓰는 번호", looksLikeScale(null, listOf(u)))
        for (n in listOf("Timemore Scale", "UMBRA-1", "ECLAIR-1", "WeighMyBru", "blackcoffee", "my_scale", "EspressiScale", "LSJ-001")) assertTrue(n, surelyScale(n, emptyList()))
    }

    @Test fun onlyScalesInList() {
        assertTrue(looksLikeScale("TIMEMORE_Dot", emptyList()))
        assertTrue(looksLikeScale(null, listOf(uuid16(0xffe0))))
        assertFalse(looksLikeScale("Galaxy Buds", emptyList()))
        assertFalse(looksLikeScale(null, emptyList()))
    }
}
