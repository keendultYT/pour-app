package com.keendult.pour.test.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** 커핑 안내 그림 (시안 mock/cup-guide). 자리는 380×292. 시각은 CupStage와 같게 */
internal enum class CupStep(override val ms: Int, override val title: String, override val text: String) : Step {
    DOSE(5200, "컵마다 가루를 담아요", "컵을 올리면 저절로 0이 돼요. 목표만큼 담고 컵을 내리면 다음 컵으로 넘어가요."),
    DRY(4200, "마른 향을 맡아요", "물을 붓기 전에 먼저 맡아요. 갈고 나서 15분 안에 물을 붓는 게 좋아요."),
    POUR(5600, "차례로 물을 부어요", "93℃ 물을 컵 가장자리까지 부어요. 저울이 있으면 첫 물이 닿을 때 시간이 저절로 시작돼요."),
    BREAK(5600, "3분이 되면 브레이크", "숟가락으로 뜬 가루를 3번 저으며 올라오는 향을 맡아요. 컵마다 때가 되면 진동으로 알려 줘요."),
    SKIM(4800, "5분이 되면 걷어내요", "위에 남은 거품과 가루를 숟가락으로 걷어내요. 숟가락은 매번 헹궈요."),
    TASTE(5600, "8분부터 맛봐요", "떠서 후루룩 맛보고 점수를 적어요. 식으면서 달라진 맛도 이어서 적어요."),
    RESULT(4600, "좋았던 순서가 나와요", "점수를 더해 높은 것부터 보여 줘요. 기록 저장을 누르면 커핑 기록에 남아요.");
    override fun paint(a: Art, p: Float) = Cups(a).draw(this, p)
}
private val CRUMB = Color(0xFF5B3A20); private val SKIN = Color(0xFFE8B48F); private val FOAM = Color(0xFFB98A5C)
private class Bit(val x: Float, val y: Float, val r: Float)
private val BITS = java.util.Random(7).let { q -> List(26) { Bit(-31 + it * 62f / 25, q.nextFloat(), q.nextFloat()) } }
private fun cl(x: Float) = x.coerceIn(0f, 1f)
private fun mark(sec: Float) = sec.toInt().let { "%d:%02d".format(it / 60, it % 60) }

private class Cups(val a: Art) {
    val c = a.c; val t = Tint(a)
    fun floor() = a.box(0f, 266f, 380f, 26f, t.desk)
    private fun half(h: Float) = 30 + 8 * h / 62
    private fun lay(lo: Float, hi: Float, col: Color) { if (hi > lo) a.fill(col) { at(3 - half(lo), -lo - 3, 3 - half(hi), -hi - 3, half(hi) - 3, -hi - 3, half(lo) - 3, -lo - 3); close() } }
    /** [dry] 바닥의 가루 높이 · [wet] 물 높이 · [top] 위에 뜬 가루 0~1 */
    fun glass(x: Float, y: Float, dry: Float = 0f, wet: Float = 0f, top: Float = 0f, k: Float = 1f) = a.move(x, y, k = k) {
        lay(0f, wet, COFFEE); lay(0f, dry, GRAIN)
        for (i in 0 until (26 * top).roundToInt()) { val u = BITS[i * 7 % 26]; a.dot(u.x, -wet - 3 - u.y * 5, 2.2f + u.r * 1.6f, if (u.r > .5f) GRAIN else CRUMB) }
        a.edge(t.glass, 3.6f) { moveTo(-38f, -62f); lineTo(-30f, -5f); quadraticTo(-29f, 0f, -24f, 0f); lineTo(24f, 0f); quadraticTo(29f, 0f, 30f, -5f); lineTo(38f, -62f) }
    }
    fun name(s: String, x: Float, hot: Boolean = false) = a.text(s, x, 285f, 15f, if (hot) c.acc else c.txt, weight = FontWeight.Bold)
    fun time(s: String, x: Float, o: Float = 1f) = a.fade(o) { a.box(x - 44, 18f, 88f, 38f, PLATE, 19f); a.text(s, x, 44f, 20f, Color.White) }
    fun smell(x: Float, y: Float, p: Float, o: Float) = listOf(-16f, 0f, 16f).forEachIndexed { i, dx ->
        val u = (p * 3 + i * .3f) % 1; val v = y - u * 26
        a.fade(o * sin(u * PI.toFloat())) { a.edge(c.amber, 3.6f) { moveTo(x + dx, v); quadraticTo(x + dx - 7, v - 8, x + dx, v - 16); quadraticTo(x + dx + 7, v - 24, x + dx, v - 32) } }
    }
    fun spoon(x: Float, y: Float, full: Color? = null) = a.move(x, y) {
        a.line(12f, -5f, 92f, -52f, t.tray, 6f); if (full != null) a.fill(full) { addOval(Rect(-15f, -6f, 15f, 2f)) }
        a.fill(t.tray) { moveTo(-19f, -3f); quadraticTo(0f, 17f, 19f, -3f); close() }
    }
    fun kettle(x: Float, y: Float, o: Float) = a.fade(o) { a.move(x, y) {
        a.edge(t.met2, 7f) { moveTo(14f, 8f); quadraticTo(-8f, 4f, -14f, -26f); quadraticTo(-16f, -36f, -28f, -33f) }; a.edge(t.met, 7f) { moveTo(74f, -26f); quadraticTo(100f, -24f, 92f, 10f) }
        a.fill(t.met2) { at(20f, -34f, 72f, -34f, 80f, 18f, 12f, 18f); close() }; a.box(34f, -43f, 24f, 9f, t.met, 3f)
    } }
    fun draw(s: CupStep, p: Float) { if (s != CupStep.RESULT) floor(); when (s) {
        CupStep.DOSE -> {
            val q = cl((p - .3f) / .36f); val b = at(p, .78f, .92f); val off = p >= .78f; val x = if (off) mix(172f, 38f, b) else mix(-70f, 172f, at(p, .04f, .2f))
            a.move(-18f, 0f) { a.box(96f, 212f, 188f, 54f, t.met, 10f); a.box(110f, 204f, 160f, 8f, t.met2, 3f); a.box(136f, 222f, 108f, 36f, Color(0xFF0C0F13), 8f); a.text(g1(if (p < .2f || b > .1f) 0f else 8.3f * q), 190f, 248f, 24f, Color.White) }
            if (q > 0 && q < 1) for (i in 0..8) { val u = (p * 11 + i / 9f) % 1; a.dot(172 + sin(i * 2.1f) * 12, mix(60f, 188f, u * u), 2.6f, GRAIN) }
            glass(x, (if (off) mix(205f, 266f, b) else 205f) - 26 * sin(cl((p - .78f) / .14f) * PI.toFloat()), dry = 13 * q); glass(328f, 266f)
            name("A", if (off) x else 172f, !off); name("B", 328f, p > .86f)
            a.chip(172f, 96f, "딱 맞아요", at(p, .67f, .71f) * (1 - at(p, .78f, .82f))); a.chip(250f, 96f, "다음은 B", at(p, .86f, .93f))
        }
        CupStep.DRY -> {
            val u = at(p, .08f, .3f) * (1 - at(p, .84f, .97f)); glass(310f, 266f, 13f); glass(70f, 266f, 13f); name("A", 70f); name("B", 190f, true); name("C", 310f)
            a.move(mix(70f, 0f, u), -14f) { a.fill(SKIN) {
                at(400f, 0f, 300f, 0f); quadraticTo(290f, 22f, 296f, 44f); quadraticTo(292f, 62f, 266f, 92f); quadraticTo(262f, 101f, 280f, 104f); quadraticTo(275f, 113f, 283f, 119f); quadraticTo(276f, 127f, 286f, 135f); quadraticTo(288f, 158f, 322f, 156f); lineTo(400f, 175f); close()
            } }
            a.move(22 * u, -92 * u, 13 * u, 190f, 240f) { glass(190f, 266f, 13f) }; smell(236f, 112f, p, at(p, .3f, .38f) * (1 - at(p, .8f, .86f)))
        }
        CupStep.POUR -> {
            val xs = listOf(54f, 160f, 266f); fun w(i: Int) = cl((p - .1f - i * .28f) / .17f)
            val n = if (p < .33f) 0 else if (p < .61f) 1 else 2; val on = (0..2).any { w(it) > 0 && w(it) < 1 }
            xs.forEachIndexed { i, x -> glass(x, 266f, 13 * (1 - w(i) * .9f), 52 * w(i), w(i)); name("ABC".substring(i, i + 1), x, on && i == n) }
            if (on) a.box(xs[n] - 2.5f, 112f, 5f, 150 - 52 * w(n), c.water, 2.5f)
            kettle(mix(xs[max(0, n - 1)], xs[n], if (n > 0) at(p, n * .28f + .02f, n * .28f + .09f) else 1f) + 30, 144f, if (p > .9f) 1 - at(p, .9f, .96f) else at(p, .01f, .07f))
            time(mark(if (p < .1f) 0f else min(80f, (p - .1f) / .28f * 30)), 190f, at(p, .08f, .12f)); a.chip(312f, 38f, "B 물 붓기", at(p, .29f, .32f) * (1 - at(p, .37f, .4f)))
        }
        CupStep.BREAK -> {
            val q = cl((p - .26f) / .42f); val n = min(3, (q * 3).toInt() + if (q > 0) 1 else 0); val on = at(p, .14f, .24f) * (1 - at(p, .72f, .82f))
            glass(190f, 266f, 12 * q, 52f, 1 - q * .72f, 2.3f); a.fade(on) { spoon(190 + sin(q * PI.toFloat() * 6 - PI.toFloat() / 2) * 44, mix(90f, 136f, on)) }
            smell(176f, 112f, p, at(p, .3f, .4f) * (1 - at(p, .86f, .95f))); time(mark(if (p < .1f) 178 + p * 20 else 180 + q * 12), 62f)
            a.chip(318f, 60f, "A 브레이크", at(p, .08f, .14f) * (1 - at(p, .22f, .26f)))
            if (q > 0 && p < .95f) { a.box(296f, 40f, 44f, 44f, c.card, 22f, line = c.acc, lw = 2f); a.text("$n", 318f, 70f, 22f, c.acc) }
        }
        CupStep.SKIM -> {
            val q = at(p, .2f, .46f); val l = at(p, .48f, .72f); val d = at(p, .72f, .84f); glass(130f, 266f, 12f, 52f, .28f * (1 - q), 2.1f)
            if (p > .76f) spoon(318f, mix(150f, 212f, d)) else spoon(mix(mix(66f, 196f, q), 318f, l), mix(134 - 74 * sin(l * PI.toFloat()), 150f, l), if (p > .3f) FOAM else null)
            val body: androidx.compose.ui.graphics.Path.() -> Unit = { at(280f, 196f, 286f, 262f); quadraticTo(287f, 266f, 291f, 266f); lineTo(345f, 266f); quadraticTo(349f, 266f, 350f, 262f); lineTo(356f, 196f) }
            a.fill(c.water, .22f) { body(); close() }; a.edge(t.glass, 3.6f, body); a.text("헹굼 물", 318f, 285f, 13f, c.txt); time("5:00", 62f)
        }
        CupStep.TASTE -> {
            val u = at(p, .1f, .22f); val v = at(p, .26f, .44f); val hits = listOf(.56f, .64f, .72f); val n = hits.count { p > it }
            glass(98f, 266f, 12f, 52f, 0f, 1.9f); a.fade((1 - at(p, .46f, .52f)) * at(p, .04f, .1f)) { spoon(98 + 6 * v, mix(mix(110f, 168f, u), 104f, v), if (v > .1f) COFFEE else null) }; time("8:00", 98f)
            a.box(214f, 16f, 148f, 300f, PLATE, 22f); a.box(221f, 25f, 134f, 300f, c.card, 14f); a.text("맛보기", 232f, 54f, 15f, c.acc, 0f); a.text("샘플 A", 344f, 54f, 12f, c.sub, 1f, FontWeight.Medium)
            listOf("향미" to if (n > 0) "%.2f".format(java.util.Locale.US, 7.25 + n * .25) else "-", "여운" to "-", "산미" to "-", "바디" to "-").forEachIndexed { i, (k, x) -> val y = 92f + i * 36; a.text(k, 232f, y, 12.5f, c.txt, 0f); a.text("−", 280f, y, 14f, c.sub); a.text(x, 309f, y, 12.5f, c.txt); a.text("+", 338f, y, 14f, c.sub); a.box(232f, y + 12, 112f, 1f, c.line) }
            hits.forEach { if (p > it - .08f && p < it + .1f) a.tap(p, it, 338f, 88f) }
        }
        CupStep.RESULT -> {
            a.box(56f, 14f, 268f, 320f, c.card, 22f, line = c.line); a.text("커핑 결과", 76f, 46f, 17f, c.txt, 0f)
            listOf(Triple("B", "에티오피아 구지", "86.25"), Triple("A", "콜롬비아 핑크 버번", "85.00"), Triple("C", "케냐 AA", "83.50")).forEachIndexed { i, (l, n, v) ->
                val u = at(p, .08f + i * .1f, .24f + i * .1f); a.fade(u) { a.move(0f, mix(26f, 0f, u)) { val y = 64f + i * 54
                    a.box(74f, y, 232f, 46f, if (i == 0) c.acc.copy(alpha = .1f) else c.card, 12f, line = if (i == 0) c.acc else c.line); a.text("${i + 1}", 92f, y + 29, 14f, c.sub); a.text("$l $n", 110f, y + 29, 14f, c.txt, 0f); a.text(v, 292f, y + 29, 16f, if (i == 0) c.acc else c.txt, 1f) } }
            }
            a.box(74f, 236f, 232f, 42f, c.btn, 12f); a.text("기록 저장", 190f, 262f, 14f, c.btnInk); a.tap(p, .72f, 190f, 257f); a.chip(250f, 41f, "기록에 남았어요", at(p, .82f, .9f))
        }
    } }
}
