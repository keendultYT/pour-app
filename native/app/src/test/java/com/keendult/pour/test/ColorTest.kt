package com.keendult.pour.test

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.keendult.pour.test.ui.Dark
import com.keendult.pour.test.ui.Light
import org.junit.Assert.assertTrue
import org.junit.Test

/** 글자색이 다시 옅어지지 않게 (DESIGN.md 앱 화면 규칙) */
class ColorTest {
    private fun ratio(a: Color, b: Color): Float { val x = a.luminance() + .05f; val y = b.luminance() + .05f; return maxOf(x, y) / minOf(x, y) }
    @Test fun textIsStrong() = listOf("어두움" to Dark, "밝음" to Light).forEach { (n, c) ->
        fun ok(what: String, t: Color, min: Float, on: List<Color>) = on.forEach { val r = ratio(t, it); assertTrue("$n $what $r", t.alpha == 1f && r >= min) }
        ok("기본", c.txt, 14f, listOf(c.bg, c.card, c.well)); ok("둘째", c.t2, 13f, listOf(c.bg, c.card, c.well)); ok("설명", c.sub, 10f, listOf(c.bg, c.card, c.well))
        ok("원 안", c.dialText, 14f, listOf(c.disc)); ok("원 안 이름", c.dialText2, 10f, listOf(c.disc))
        listOf(c.amber, c.water).forEach { ok("원 안 색", it, 4.5f, listOf(c.disc)) }
    }
}
