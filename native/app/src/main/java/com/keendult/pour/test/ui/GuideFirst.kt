package com.keendult.pour.test.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** 처음 쓰는 사람을 위한 안내 셋 (시안: pour-guide mock/today-card). 자리는 380×292 */

/** 저울 화면: 켜기, 영점, 붓기, 끝, 간단히 레시피 따라 하기 */
internal enum class ScaleStep(override val ms: Int, override val title: String, override val text: String) : Step {
    ON(3800, "저울을 켜요", "켜면 저절로 연결돼요. 폰에서 찾거나 고르지 않아도 돼요."),
    ZERO(4600, "다 올리고 영점을 눌러요", "서버와 드리퍼를 올리고 가루까지 넣은 다음 눌러요. 그때부터 부은 물만 나와요."),
    POUR(5400, "시작을 누르고 부어요", "무게, 시간, 유량이 같이 나와요. 자동 시작을 켜 두면 붓기만 해도 돼요."),
    END(4600, "드리퍼를 들면 끝나요", "곡선과 함께 저장 창이 나와요. 저장하면 기록에서 다시 볼 수 있어요."),
    SIMPLE(6000, "레시피도 여기서 고를 수 있어요", "'레시피 고르기'를 눌러요. 내리는 동안 목표 g과 시간을 간단히 알려 줘요."),
    DETAIL(5200, "처음이면 레시피북이 쉬워요", "원두 계량부터 가루 넣기까지 한 단계씩, 붓는 방법도 자세히 알려 줘요.");
    override fun paint(a: Art, p: Float) = Rig(a).scale(this, p)
}

/** 레시피북: 저울로 한 단계씩 따라 내리기 */
internal enum class FollowStep(override val ms: Int, override val title: String, override val text: String) : Step {
    PICK(4600, "레시피를 하나 골라요", "처음이면 랜스 더블블룸 15g이 쉬워요. 고르고 '저울로 내리기'를 누르면 시작돼요."),
    BEANS(5000, "원두부터 계량해요", "컵에 원두를 목표만큼 담아요. 다 담고 컵을 내리면 저절로 다음으로 넘어가요."),
    STACK(5600, "서버, 드리퍼 순서로 올려요", "올릴 때마다 다음으로 넘어가요. 필터를 적신 물은 버리고, 갈린 가루를 넣어요."),
    POUR(5200, "물을 부으면 바로 시작돼요", "시작 버튼은 누르지 않아도 돼요. 남은 g을 보면서 목표에 닿으면 멈춰요."),
    WAIT(6200, "기다렸다가 또 부어요", "다음에 부을 때까지 남은 시간이 나와요. 시간이 되면 다음 목표까지 부어요."),
    END(5200, "드리퍼를 들면 끝나요", "물이 다 빠지면 드리퍼를 들어요. 잠시 뒤 점수와 곡선이 나오고 기록에 남아요.");
    override fun paint(a: Art, p: Float) = Rig(a).follow(this, p)
}

/** 블루투스 저울 없이 책처럼 보면서 내리기 */
internal enum class BookStep(override val ms: Int, override val title: String, override val text: String) : Step {
    PICK(4600, "레시피북에서 하나 골라요", "처음이면 랜스 더블블룸 15g이 쉬워요. 블루투스 저울은 없어도 돼요."),
    OPEN(3800, "'저울 없이 책처럼 보기'", "레시피가 책처럼 한 장씩 펼쳐져요. 무게는 집에 있는 주방 저울로 봐요."),
    READY(4400, "첫 장에서 준비물을 챙겨요", "서버와 드리퍼를 주방 저울에 올리고, 가루까지 넣은 다음 0으로 맞춰요."),
    START(5600, "물을 부을 때 시작을 눌러요", "화면에 나온 무게까지 부어요. 숫자는 주방 저울을 보면 돼요."),
    TURN(5400, "시간이 되면 장이 넘어가요", "진동으로도 알려 줘요. 폰을 만지지 않아도 다음에 부을 양이 바로 나와요."),
    TASTE(4400, "맛을 남기면 다음이 쉬워요", "다 내린 뒤 맛을 고르면, 다음에 무엇을 바꿀지 한 줄로 알려 줘요.");
    override fun paint(a: Art, p: Float) = Rig(a).book(this, p)
}

private val B = FontWeight.Bold; private val M = FontWeight.Medium
private val LIT = Color(0xFF34D399); private val BEAN = Color(0xFF5A341A); private val WET = Color(0xFF8A5A34)
private class Drop(val x: Float, val r: Float)
private val SEEDS = List(26) { Drop((it * 37 % 53) / 53f, (it * 47 % 180).toFloat()) }
private fun cl(x: Float) = x.coerceIn(0f, 1f)
private fun two(n: Int) = n.toString().padStart(2, '0')
private fun mmss(s: Float) = s.toInt().let { "${two(it / 60)}:${two(it % 60)}" }
private fun mss(s: Float) = s.toInt().let { "${it / 60}:${two(it % 60)}" }

internal class Rig(val a: Art) {
    val c = a.c; val t = Tint(a); val pick = c.acc.copy(alpha = .14f)
    fun tx(s: String, x: Float, y: Float, z: Float, col: Color, side: Float = .5f, w: FontWeight = FontWeight.SemiBold) = a.text(s, x, y, z, col, side, w)
    fun shape(col: Color, vararg p: Float) = a.fill(col) { at(*p); close() }
    fun edge(col: Color, w: Float, vararg p: Float) = a.edge(col, w) { at(*p) }

    // ---------- 물건 ----------
    fun floor() = a.box(0f, 266f, 380f, 26f, t.desk)
    fun base() { a.box(20f, 244f, 188f, 22f, t.met, 6f); a.dot(194f, 255f, 4f, LIT) }
    fun server(q: Float = 0f) {
        if (q > 0) { val y = mix(241f, 196f, q); val w = mix(40f, 24f, (241 - y) / 56); shape(COFFEE, 74f, 241f, 154f, 241f, 114 + w, y, 114 - w, y) }
        a.edge(t.glass, 4f) { moveTo(88f, 180f); lineTo(72f, 235f); quadraticTo(71f, 243f, 80f, 243f); lineTo(148f, 243f); quadraticTo(157f, 243f, 156f, 235f); lineTo(140f, 180f) }
    }
    fun drip(wet: Float, gr: Float, col: Color = WET) {
        shape(c.card, 68f, 118f, 160f, 118f, 125f, 174f, 103f, 174f); edge(t.glass, 4f, 68f, 118f, 160f, 118f, 125f, 174f, 103f, 174f, 68f, 118f)
        if (wet > 0) { val y = mix(154f, 126f, wet); val w = mix(18f, 38f, wet); shape(col, 114 - w, y, 114 + w, y, 123f, 171f, 105f, 171f) }
        if (gr > 0) { val y = mix(172f, 154f, gr); val w = mix(9f, 19f, gr); shape(GRAIN, 114 - w, y, 114 + w, y, 123f, 172f, 105f, 172f) }
        a.box(105f, 174f, 18f, 9f, t.glass, 2f)
    }
    fun kettle(k: Float) = a.fade(k) { a.move(mix(-70f, 0f, k), 0f) {
        shape(t.met, 8f, 40f, 46f, 40f, 54f, 90f, 0f, 90f); a.box(5f, 33f, 44f, 8f, t.met, 4f); a.dot(27f, 31f, 4f, t.met)
        a.edge(t.met, 7f) { moveTo(50f, 80f); cubicTo(76f, 78f, 62f, 44f, 94f, 42f) }
    } }
    fun water(y: Float) = a.edge(c.water, 5f) { moveTo(97f, 43f); quadraticTo(113f, 46f, 114f, y) }
    /** 폰 옆 좁은 자리의 주전자: 오른쪽에서 */
    fun kettleRight(k: Float, on: Boolean, y: Float) = a.d.withFlip { kettle(k); if (on) water(y) }
    private fun androidx.compose.ui.graphics.drawscope.DrawScope.withFlip(f: () -> Unit) { drawContext.canvas.save(); drawContext.transform.translate(286f, 0f); drawContext.transform.scale(-1f, 1f, Offset.Zero); drawContext.transform.translate(-114f, 0f); f(); drawContext.canvas.restore() }
    fun stream(h: Float) = a.box(112.5f, 183f, 3f, h, COFFEE)
    fun grounds(p: Float) { for (i in 0 until 14) { val k = (p * 9 + i / 14f) % 1; a.dot(104f + i * 13 % 21, mix(60f, 156f, k), 1.9f, GRAIN) } }
    fun bean(x: Float, y: Float, r: Float) = a.move(x, y, r) { a.fill(BEAN) { addOval(Rect(-6.5f, -4.4f, 6.5f, 4.4f)) }; a.edge(Color(0xFFC08A5A), 1f) { moveTo(-5f, 0f); quadraticTo(0f, 2.4f, 5f, 0f) } }

    // ---------- 원 ----------
    fun dots(x: Float, y: Float, r: Float, on: Float) {
        for (i in 0 until 60) { val u = i / 60f * 2 * PI.toFloat() - PI.toFloat() / 2; a.dot(x + cos(u) * r, y + sin(u) * r, if (i % 5 != 0) 1.3f else 2f, if (i < on * 60) c.dotOn else c.dotOff) }
        if (on > 0 && on < 1) { val u = on * 2 * PI.toFloat() - PI.toFloat() / 2; a.dot(x + cos(u) * r, y + sin(u) * r, 4.5f, ORANGE) }
    }
    fun disc(x: Float, y: Float, r: Float) { a.dot(x, y, r, c.disc); a.ring(x, y, r, c.line, 1f) }
    fun dial(big: String, lab: String, sub: String, ring: Float, top: String = "", time: String = "", low: String = "") {
        val x = 292f; val y = 112f; val on = time.isNotEmpty(); disc(x, y, 78f); dots(x, y, 70.5f, ring)
        if (top.isNotEmpty()) tx(top, x, y - 27, 12f, c.sub); tx(big, x, y + if (on) 8 else 11, if (on) 31f else 34f, c.txt); tx(lab, x, y + if (on) 22 else 29, 11f, c.sub)
        if (on) tx(time, x, y + 42, 15f, c.txt); if (sub.isNotEmpty()) tx(sub, x, y + 105, 18f, c.acc, w = B); if (low.isNotEmpty()) tx(low, x, y + 125, 13f, c.sub)
    }
    /** 레시피 없는 저울 화면의 원 */
    fun free(w: Float, sec: Float, flow: Float) {
        val x = 292f; val y = 112f; disc(x, y, 78f); dots(x, y, 70.5f, 0f); tx(g1(w), x, y - 2, 30f, c.txt); tx("무게(g)", x, y + 13, 10f, c.sub)
        tx(mmss(sec), x - 25, y + 34, 14.5f, c.txt); tx(g1(flow), x + 27, y + 34, 14.5f, c.water); tx("시간", x - 25, y + 46, 9f, c.sub); tx("유량(g/s)", x + 27, y + 46, 9f, c.sub); a.line(x + 1, y + 23, x + 1, y + 45, c.line, 1f)
    }
    private val names = listOf("계량", "서버", "드리퍼", "린싱", "가루", "WDT")
    fun steps(n: Int, f: Float, x0: Float = 208f, y: Float = 228f, w: Float = 28f, z: Float = 9.5f) = names.forEachIndexed { i, s ->
        val x = x0 + i * w; a.box(x, y, w - 3, 3.5f, if (i < n) c.txt else c.line, 2f); if (i == n) a.box(x, y, (w - 3) * cl(f), 3.5f, ORANGE, 2f); tx(s, x + (w - 3) / 2, y + 17, z, if (i == n) c.acc else c.sub)
    }
    private fun dip(p: Float, z: Float) = if (z < 0) 1f else 1 - .1f * at(p, z, z + .05f) * (1 - at(p, z + .07f, z + .13f))
    fun buttons(p: Float, run: Boolean, zero: Float, go: Float) {
        a.move(240f, 224f, k = dip(p, zero)) { a.dot(0f, 0f, 16f, c.card); a.ring(0f, 0f, 15.5f, c.line, 1f); edge(c.txt, 1.8f, -7f, 0f, 7f, 0f); edge(c.txt, 1.8f, -4f, -3f, -7f, 0f, -4f, 3f); edge(c.txt, 1.8f, 4f, -3f, 7f, 0f, 4f, 3f) }
        a.move(292f, 224f, k = dip(p, go)) { if (run) { a.box(-19f, -19f, 38f, 38f, ORANGE, 11f); a.box(-6f, -6f, 12f, 12f, c.btnInk, 2.5f) } else { a.dot(0f, 0f, 21f, ORANGE); shape(c.btnInk, -5f, -7f, 8f, 0f, -5f, 7f) } }
        a.move(344f, 224f) { a.dot(0f, 0f, 16f, c.card); a.ring(0f, 0f, 15.5f, c.line, 1f); a.edge(c.txt, 1.8f) { arcTo(Rect(-6f, -6f, 6f, 6f), -138f, 286f, true) }; edge(c.txt, 1.8f, -8f, -5f, -4.5f, -4f, -4f, -8f) }
        tx("영점", 240f, 258f, 10.5f, c.sub); tx(if (run) "정지" else "시작", 292f, 258f, 10.5f, c.sub); tx("리셋", 344f, 258f, 10.5f, c.sub)
    }
    fun wide(x: Float, y: Float, w: Float, h: Float, s: String, main: Boolean, z: Float = 14f, r: Float = 10f, k: Float = 1f) = a.move(x + w / 2, y + h / 2, k = k) { a.box(-w / 2, -h / 2, w, h, if (main) ORANGE else c.card, r, line = if (main) null else c.line); tx(s, 0f, z * .36f, z, if (main) c.btnInk else c.txt, w = B) }

    // ---------- 폰 화면 ----------
    fun phone(x: Float, y: Float, w: Float, h: Float, f: () -> Unit) { a.box(x, y, w, h, c.bg, 22f, line = c.line); a.d.clipRect(x + 1, maxOf(0f, y + 1), x + w - 1, minOf(292f, y + h)) { f() } }
    fun card(y: Float, name: String, sub: String, first: Boolean, on: Boolean) {
        a.box(84f, y, 212f, 72f, c.card, 11f, line = if (first) ORANGE else c.line, lw = if (first) 1.6f else 1f); if (on) a.box(84f, y, 212f, 72f, pick, 11f)
        if (first) tx("처음이면 이것부터", 96f, y + 19, 10.5f, c.acc, 0f, B); tx(name, 96f, y + if (first) 38 else 30, 14f, c.txt, 0f, B); tx(sub, 96f, y + if (first) 56 else 50, 11f, c.sub, 0f, M)
    }
    /** 저울 탭에서 레시피북 탭으로 */
    fun toBook(p: Float, quiet: Boolean = true) = phone(70f, -20f, 240f, 322f) {
        val k = at(p, .3f, .42f)
        a.fade(1 - k) { disc(190f, 106f, 72f); tx("0.0", 190f, 118f, 36f, c.txt) }
        a.fade(k) { a.move(0f, mix(18f, 0f, k)) {
            if (k > .6f) a.d.bloom("레시피북", 86f, 10f, .17f, c.txt, ORANGE, c.bg); tx("기록", 178f, 31f, 11.5f, c.sub, 0f); tx("커뮤니티", 210f, 31f, 11.5f, c.sub, 0f)
            card(52f, "랜스 더블블룸 · 15g", "15 → 225g · 90~92℃ · 2:00~2:30", true, p > .68f); card(134f, "테츠 카스야 4:6 · 20g", "20 → 300g · 92℃ · 3분 안팎", false, false)
        } }
        a.line(71f, 226f, 309f, 226f, c.line, 1f)
        listOf("저울" to 98f, "레시피북" to 144f, "원두/도감" to 190f, "입자 분석" to 236f, "커핑" to 282f).forEachIndexed { i, (s, x) ->
            val on = if (k > .5f) i == 1 else i == 0; val col = if (on) c.acc else c.txt; if (on) a.box(x - 17, 232f, 34f, 20f, pick, 10f)
            a.move(x, 242f) { when (i) {
                0 -> { a.box(-6f, -3f, 12f, 9f, Color.Transparent, 2.5f, line = col, lw = 1.6f); edge(col, 1.6f, -5f, -6f, 5f, -6f) }
                1 -> edge(col, 1.6f, 0f, -4f, -7f, -6f, -7f, 5f, 0f, 7f, 7f, 5f, 7f, -6f, 0f, -4f, 0f, 7f)
                2 -> a.move(0f, 0f, 34f) { a.edge(col, 1.6f) { addOval(Rect(-7f, -4.6f, 7f, 4.6f)) } }
                3 -> { a.dot(-3f, -3f, 3.4f, col); a.dot(4f, 1f, 2.4f, col); a.dot(-2f, 5f, 1.9f, col) }
                else -> { edge(col, 1.6f, -6f, -3f, 5f, -3f, 4f, 5f, -5f, 5f, -6f, -3f); edge(col, 1.6f, 5f, -1f, 8f, -1f, 8f, 3f, 4.5f, 3f) }
            } }
            tx(s, x, 267f, 10f, col)
        }
        if (!quiet) a.tap(p, .16f, 144f, 244f); a.tap(p, .62f, 240f, 86f)
    }
    /** 레시피를 연 화면. [scale] = 저울로, 아니면 책으로 */
    fun open(p: Float, scale: Boolean) = phone(70f, 14f, 240f, 310f) {
        tx("랜스 더블블룸 · 15g", 88f, 44f, 13f, c.txt, 0f, B); tx("세 번에 나눠 부어요", 88f, 76f, 19f, c.txt, 0f, B); tx("원두 15g, 물 225g이에요", 88f, 97f, 12f, c.sub, 0f, M)
        listOf("0:00 1차 뜸" to "45g까지", "0:30 2차 뜸" to "90g까지", "1:00 마지막 푸어" to "225~240g까지").forEachIndexed { i, (l, r) -> val y = 126f + i * 24; a.fade(at(p, .04f + i * .06f, .14f + i * .06f)) { a.dot(93f, y - 4, 3f, ORANGE); tx(l, 104f, y, 12f, c.sub, 0f, M); tx(r, 292f, y, 12f, c.txt, 1f, B) } }
        wide(86f, 195f, 208f, 38f, if (scale) "저울로 내리기" else "저울 없이 책처럼 보기", true, k = 1 - .04f * at(p, .5f, .56f) * (1 - at(p, .6f, .68f))); wide(86f, 242f, 208f, 34f, if (scale) "저울 없이 책처럼 보기" else "저울 연결하고 내리기", false, 13f)
        a.tap(p, .46f, 250f, 216f)
        val u = if (scale) 0f else at(p, .74f, .94f)
        if (u > 0) a.move(mix(240f, 0f, u), 0f) { a.box(71f, 15f, 238f, 310f, c.bg, 22f); tx("준비", 92f, 56f, 13f, c.acc, 0f, B); tx("물 끓이는 동안", 92f, 86f, 20f, c.txt, 0f, B); tx("이것만 챙겨요", 92f, 112f, 20f, c.txt, 0f, B); tx("원두", 92f, 148f, 13f, c.sub, 0f, M); tx("15g", 290f, 148f, 13f, c.txt, 1f, B); tx("물", 92f, 176f, 13f, c.sub, 0f, M); tx("90~92℃ · 225g", 290f, 176f, 13f, c.txt, 1f, B) }
    }

    // ---------- 저울로 한 단계씩 ----------
    fun follow(s: FollowStep, p: Float) { when (s) {
        FollowStep.PICK -> if (p < .46f) toBook(.42f + p * .66f) else open((p - .46f) / .54f, true)
        FollowStep.BEANS -> {
            floor(); base(); val f = cl((p - .1f) / .5f); val up = at(p, .76f, .92f)
            a.move(mix(0f, -26f, up), mix(0f, -60f, up)) { SEEDS.take((f * 26).toInt()).forEachIndexed { i, b -> val r = i / 7; bean(83f + i % 7 * 10 + r % 2 * 4, 234f - r * 8, b.r) }; edge(t.glass, 4f, 72f, 196f, 78f, 242f, 150f, 242f, 156f, 196f) }
            if (f > 0 && f < 1) SEEDS.forEachIndexed { i, b -> val k = (f * 26 - i) * .55f; if (k > -1 && k < 0) bean(96 + b.x * 36, mix(210f, 70f, -k), b.r + k * 200) }
            a.fade(1 - at(p, .6f, .66f)) { shape(BEAN, 84f, 20f, 144f, 20f, 138f, 66f, 90f, 66f) }
            val off = p > .8f; dial(g1(if (off) 0f else 15 * f), "원두(g)", if (f >= 1) "" else "목표 15g", if (off) 0f else f); steps(if (p > .88f) 1 else 0, if (p > .88f) 0f else f); a.chip(292f, 212f, "딱 맞아요", at(p, .62f, .68f) * (1 - at(p, .82f, .88f)))
        }
        FollowStep.STACK -> {
            floor(); base(); val sv = at(p, .04f, .18f); val d = at(p, .26f, .4f); val n = if (p < .2f) 0 else if (p < .42f) 1 else if (p < .68f) 2 else 3; val g = at(p, .78f, .92f)
            a.move(0f, mix(-250f, 0f, sv)) { server() }; if (p > .24f) a.move(0f, mix(-200f, 0f, d)) { drip(if (p in .46f.. .62f) at(p, .46f, .52f) * (1 - at(p, .56f, .64f)) else 0f, g, Color(0xFFA9C4F5)) }
            kettle(at(p, .42f, .47f) * (1 - at(p, .57f, .62f))); if (p > .47f && p < .56f) water(140f); if (p > .74f && p < .92f) grounds(p - .74f)
            val v = when (n) { 0 -> 0f; 1 -> 182.4f; 2 -> 266.1f; else -> 15 * g }; dial(g1(v), if (n > 2) "가루(g)" else "무게(g)", listOf("서버", "드리퍼", "필터 린싱", "목표 15g")[n], if (n > 2) v / 15 else 0f); steps(n + 1, if (n > 2) g else .5f)
        }
        FollowStep.POUR -> {
            floor(); base(); val w = 45 * cl((p - .14f) / .62f); server(.18f * at(p, .4f, 1f)); drip(at(p, .2f, .7f) * .75f, 1f); kettle(at(p, .02f, .1f) * (1 - at(p, .77f, .85f)))
            if (w > 0 && w < 45) water(mix(150f, 130f, at(p, .2f, .7f))); if (p > .4f) stream(mix(58f, 50f, at(p, .4f, 1f)))
            val sec = if (w > 0) ((p - .14f) * 10.5f).roundToInt().coerceAtMost(9) else 0
            dial(g1(w), "무게(g)", if (w >= 45) "" else if (w > 0) "${g1(45 - w)}g 더" else "물을 부어요", w / 45, "1/3 푸어", "00:0$sec", if (w >= 45) "" else "45g까지 부어요"); a.chip(292f, 222f, "딱 맞았어요", at(p, .78f, .84f))
        }
        FollowStep.WAIT -> {
            floor(); base(); val sec0 = mix(9f, 30f, cl(p / .52f)); val w = 45 + 45 * cl((p - .56f) / .32f); val wait = p < .54f
            server(mix(.18f, .45f, p)); drip(if (p < .56f) mix(.75f, .1f, at(p, 0f, .5f)) else mix(.1f, .85f, at(p, .56f, .88f)), 1f); if (p < .36f || p > .6f) stream(mix(50f, 36f, p))
            kettle(at(p, .47f, .55f) * (1 - at(p, .89f, .96f))); if (p > .56f && p < .88f) water(mix(150f, 128f, at(p, .56f, .88f)))
            val sec = if (p < .52f) sec0 else 30 + (p - .56f) * 20
            dial(g1(w), "무게(g)", if (wait) "다음 ${ceil(30 - sec0).toInt()}초" else if (w < 90) "${g1(90 - w)}g 더" else "", if (wait) (sec0 - 9) / 21 else (w - 45) / 45, if (wait) "대기" else "2/3 푸어", "00:" + two(sec.roundToInt().coerceAtLeast(0)), if (wait) "0:30에 90g까지" else if (w < 90) "90g까지 부어요" else "")
            a.chip(292f, 222f, "또 맞았어요", at(p, .9f, .95f))
        }
        FollowStep.END -> {
            floor(); base(); server(1f); val u = at(p, .12f, .34f); a.move(mix(0f, -60f, u), mix(0f, -190f, u)) { drip(.05f, 1f) }; val k = at(p, .42f, .62f)
            a.fade(1 - k) { dial("225.0", "무게(g)", if (p < .3f) "드리퍼를 들어요" else "", 1f, time = "02:14") }
            a.fade(k) { a.move(0f, mix(26f, 0f, k)) {
                a.box(210f, 34f, 156f, 206f, c.card, 14f, line = c.line); tx("추출 완료", 224f, 60f, 13f, c.acc, 0f, B); tx("${(97 * at(p, .5f, .8f)).roundToInt()}", 312f, 104f, 42f, c.txt, 1f, B); tx("점", 318f, 104f, 15f, c.sub, 0f)
                a.d.clipRect(218f, 120f, 226 + 140 * at(p, .56f, .92f), 230f) { edge(c.water, 3.5f, 224f, 216f, 234f, 196f, 262f, 196f, 272f, 176f, 298f, 176f, 326f, 134f, 352f, 134f) }; a.line(224f, 222f, 352f, 222f, c.line, 1.5f)
            } }
        }
    } }

    // ---------- 저울 없이: 왼쪽은 책, 오른쪽은 주방 저울 ----------
    private fun kit(v: String) { a.box(20f, 244f, 188f, 22f, t.film, 6f, line = t.glass); a.box(150f, 248f, 48f, 14f, Color(0xFFC9D6C4), 3f); tx("${v}g", 193f, 259f, 11f, Color(0xFF1D2A1A), 1f, B) }
    private fun bar(n: Int) { for (i in 0..5) a.box(22f + i * 25, 30f, 22f, 3f, if (i < n) c.txt else if (i == n) ORANGE else c.line, 1.5f) }
    private fun prepPage() { tx("준비", 24f, 56f, 12f, c.acc, 0f, B); tx("이것만 챙겨요", 24f, 78f, 17f, c.txt, 0f, B); listOf("원두" to "15g", "분쇄도" to "굵은 설탕 정도", "물" to "90~92℃ · 225g", "드리퍼" to "V60 스타일").forEachIndexed { i, (k, v) -> val y = 104f + i * 25; tx(k, 24f, y, 11f, c.sub, 0f, M); tx(v, 166f, y, 11.5f, c.txt, 1f, B); a.line(24f, y + 8, 166f, y + 8, c.line, 1f) } }
    private fun pourPage(at: String, n: String, w: String) { tx(at, 24f, 56f, 12f, c.acc, 0f, B); tx(n, 24f, 78f, 17f, c.txt, 0f, B); tx(w, 24f, 130f, 46f, c.txt, 0f); tx("까지 · +45g 붓기", 24f, 152f, 12.5f, c.sub, 0f) }
    private fun timer(v: String, say: String, b: String) { a.box(20f, 212f, 150f, 42f, c.card, 10f, line = c.line); tx(v, 30f, 232f, 17f, c.txt, 0f, B); tx(say, 30f, 247f, 10f, c.sub, 0f, M); a.box(126f, 220f, 38f, 26f, c.card, 7f, line = c.line); tx(b, 145f, 237f, 11f, c.acc, w = B) }
    private fun foot() { wide(20f, 262f, 48f, 26f, "이전", false, 11f, 7f); wide(74f, 262f, 96f, 26f, "다음", true, 11f, 7f) }
    private fun turn(k: Float, x: () -> Unit, y: () -> Unit) { if (k < 1) a.move(-166 * k, 0f) { x() }; if (k > 0) a.move(166 * (1 - k), 0f) { y() } }
    private fun side(f: () -> Unit) = a.move(172f, 0f) { f() }
    fun book(s: BookStep, p: Float) { when (s) {
        BookStep.PICK -> toBook(.42f + p * .58f)
        BookStep.OPEN -> open(p, false)
        BookStep.READY -> {
            floor(); phone(12f, 12f, 166f, 300f) { bar(0); prepPage(); timer("0:00", "첫 물을 부을 때 눌러요", "시작"); foot() }
            side {
                kit(if (p < .3f) "0" else if (p < .56f) "266" else if (p < .62f) "0" else if (p < .84f) "${(15 * at(p, .64f, .8f)).roundToInt()}" else if (p < .9f) "15" else "0")
                a.move(0f, mix(-250f, 0f, at(p, .06f, .24f))) { server() }; a.move(0f, mix(-200f, 0f, at(p, .28f, .46f))) { drip(0f, at(p, .66f, .8f)) }; if (p > .62f && p < .8f) grounds(p - .62f); a.tap(p, .5f, 174f, 255f); a.tap(p, .84f, 174f, 255f)
            }
            a.chip(286f, 76f, "0으로 맞춰요", at(p, .9f, .95f))
        }
        BookStep.START -> {
            floor(); val on = p > .2f; val w = 45 * cl((p - .3f) / .52f); val k = at(p, .2f, .32f); val f = at(p, .32f, .8f)
            phone(12f, 12f, 166f, 300f) { bar(if (k > .5f) 1 else 0); turn(k, ::prepPage) { pourPage("0:00", "1차 뜸", "45g") }; timer(mss(if (on) (p - .2f) * 11 else 0f), if (on) "45g까지 부어요" else "첫 물을 부을 때 눌러요", if (on) "정지" else "시작"); foot(); a.tap(p, .12f, 145f, 234f) }
            side { kit("${w.roundToInt()}"); server(.18f * at(p, .5f, 1f)); drip(f * .75f, 1f); if (p > .5f) stream(mix(58f, 50f, at(p, .5f, 1f))) }
            kettleRight(at(p, .2f, .29f) * (1 - at(p, .83f, .92f)), p > .3f && p < .82f, mix(150f, 130f, f)); a.chip(286f, 86f, "45g에서 멈춰요", at(p, .86f, .92f))
        }
        BookStep.TURN -> {
            floor(); val sec = mix(18f, 30f, cl(p / .38f)) + maxOf(0f, p - .38f) * 11; val k = at(p, .38f, .5f); val w = 45 + 45 * cl((p - .54f) / .34f); val buzz = p > .36f && p < .44f
            a.move(if (buzz) sin(p * 600) * 1.8f else 0f, 0f) { phone(12f, 12f, 166f, 300f) { bar(if (k > .5f) 2 else 1); turn(k, { pourPage("0:00", "1차 뜸", "45g") }) { pourPage("0:30", "2차 뜸", "90g") }; timer(mss(sec), if (p < .38f) "0:30까지 기다려요" else "90g까지 부어요", "정지"); foot() } }
            if (buzz) for (q in 0..1) edge(ORANGE, 2.5f, 184f + q * 6, 120f - q * 8, 188f + q * 6, 146f, 184f + q * 6, 172f + q * 8)
            side { kit("${w.roundToInt()}"); server(mix(.18f, .45f, p)); drip(if (p < .54f) mix(.7f, .12f, at(p, 0f, .5f)) else mix(.12f, .85f, at(p, .54f, .88f)), 1f); if (p < .34f || p > .6f) stream(mix(50f, 36f, p)) }
            kettleRight(at(p, .44f, .53f) * (1 - at(p, .89f, .96f)), p > .54f && p < .88f, mix(150f, 128f, at(p, .54f, .88f)))
        }
        BookStep.TASTE -> {
            phone(70f, 14f, 240f, 310f) {
                tx("기록", 90f, 48f, 13f, c.acc, 0f, B); tx("맛은 어땠어요?", 90f, 78f, 21f, c.txt, 0f, B)
                listOf("시다" to 90f, "좋다" to 158f, "쓰다" to 226f).forEachIndexed { i, (n, x) -> val on = p > .36f && i == 1; a.box(x, 98f, 62f, 36f, if (on) pick else c.card, 10f, line = if (on) ORANGE else c.line, lw = if (on) 1.8f else 1f); tx(n, x + 31, 121f, 14f, if (on) c.acc else c.txt, w = B) }
                a.tap(p, .28f, 189f, 118f); val u = at(p, .42f, .54f); a.fade(u) { a.move(0f, mix(8f, 0f, u)) { tx("좋아요. 다음에도", 90f, 164f, 14f, c.sub, 0f); tx("그대로 내리면 돼요.", 90f, 184f, 14f, c.sub, 0f) } }
                wide(86f, 218f, 208f, 38f, "기록 남기기", true); a.tap(p, .68f, 250f, 238f)
            }
            a.chip(190f, 274f, "책 기록으로 남아요", at(p, .84f, .92f))
        }
    } }

    // ---------- 저울 화면 ----------
    /** 저울 켜기. [p] = 되풀이(손가락 → 전파), [k] = 붙은 정도 */
    fun power(p: Float, k: Float) {
        floor(); a.box(20f, 244f, 188f, 22f, t.met, 6f); val lit = maxOf(k, at(p, .3f, .36f) * (1 - at(p, .92f, 1f))); a.dot(182f, 255f, 8f, t.met2); a.dot(182f, 255f, 4f, if (lit > .4f) LIT else Color(0xFF7B838F)); a.fade(lit) { tx("0.0", 62f, 260f, 13f, Color.White, w = B) }; server(); drip(0f, 0f)
        phone(226f, 30f, 132f, 310f) {
            a.fade(1 - k) { a.box(246f, 38f, 92f, 28f, c.card, 14f, line = c.acc, lw = 1.5f); tx("저울 연결", 292f, 56.5f, 12f, c.acc, w = B) }
            a.fade(k) { a.box(246f, 38f, 92f, 28f, c.card, 14f, line = c.line); a.dot(260f, 52f, 3.6f, c.green); tx("Basic 3", 269f, 56.5f, 12f, c.txt, 0f) }
            disc(292f, 148f, 54f); a.fade(1 - k) { tx("-", 292f, 158f, 30f, c.txt) }; a.fade(k) { tx("0.0", 292f, 158f, 30f, c.txt); tx("연결됐어요", 292f, 226f, 13f, c.green, w = B) }
        }
        a.fade(1 - k) {
            for (i in 0..2) a.fade(at(p, .38f + i * .09f, .5f + i * .09f) * (1 - at(p, .82f, .94f))) { val r = 16f + i * 11; a.edge(ORANGE, 3f) { arcTo(Rect(Offset(182 - r, 240 - r), Size(r * 2, r * 2)), -66f, 54f, true) } }
            a.tap(p, .2f, 182f, 255f)
        }
    }
    /** 레시피 이름 앞의 푸어 막대 */
    private fun bars(col: Color, vararg h: Float) { h.forEachIndexed { i, x -> a.box(86f + i * 6, 90f - x, 4f, x, col, 2f) } }
    /** 저울 화면 위쪽과 레시피 고르는 창 */
    private fun pickHere(p: Float) = phone(70f, 14f, 240f, 310f) {
        a.d.bloom("BLOOM", 86f, 26f, .14f, c.txt, c.txt, c.bg); a.box(222f, 28f, 74f, 26f, c.card, 13f, line = c.line); a.dot(235f, 41f, 3.6f, c.green); tx("Basic 3", 243f, 45f, 11f, c.txt, 0f)
        val done = at(p, .8f, .88f); a.fade(1 - done) { bars(c.sub.copy(alpha = .5f), 5f, 8f, 11f); tx("레시피 고르기", 109f, 88f, 14f, c.acc, 0f, B) }; a.fade(done) { bars(ORANGE, 5f, 5f, 15f); tx("랜스 더블블룸 · 15g", 109f, 88f, 14f, c.txt, 0f, B) }
        disc(190f, 190f, 80f); a.fade(1 - done) { tx("0.0", 190f, 202f, 38f, c.txt) }; a.tap(p, .1f, 128f, 84f)
        val u = at(p, .2f, .34f) * (1 - at(p, .74f, .84f))
        if (u > 0) { a.box(70f, 14f, 240f, 310f, Color.Black, 22f, .4f * u); a.move(0f, mix(215f, 0f, u)) {
            a.box(80f, 92f, 220f, 220f, c.card, 18f, line = c.line); tx("무엇으로 내릴까요", 98f, 120f, 15f, c.txt, 0f, B)
            listOf("랜스 더블블룸 · 15g" to "15 → 225g · 2:00~2:30", "글리치 V60 · 15.5g" to "15.5 → 260g · 86~90℃", "테츠 10푸어 · 20g" to "20 → 300g · 3:00~3:30").forEachIndexed { i, (n, x) -> val y = 136f + i * 52; if (i == 0) a.box(90f, y, 200f, 46f, if (p > .62f) pick else Color.Transparent, 10f, line = ORANGE, lw = 1.5f); tx(n, 102f, y + 20, 13.5f, c.txt, 0f, B); tx(x, 102f, y + 36, 11f, c.sub, 0f, M) }
        }; a.tap(p, .56f, 224f, 160f) }
    }
    private fun oneByOne(p: Float) {
        if (p < .42f) return toBook(p / .42f * .5f, false)
        toBook(.55f); val k = at(p, .42f, .5f); val q = cl((p - .5f) / .46f) * 6; val n = q.toInt().coerceAtMost(5)
        val l = listOf("원두 계량" to "목표 15g", "서버 올리기" to "빈 서버를 올려요", "드리퍼 올리기" to "필터까지 같이 올려요", "필터 린싱" to "뜨거운 물로 적셔요", "가루 넣기" to "갈린 가루를 넣어요", "WDT" to "가루를 고르게 펴요")[n]
        a.fade(k) { a.box(70f, -20f, 240f, 340f, c.bg, 22f, line = c.line); tx("랜스 더블블룸 · 15g", 88f, 34f, 13.5f, c.txt, 0f, B); steps(n, q - n, 86f, 48f, 35f, 10.5f); disc(190f, 158f, 72f); tx("${n + 1}/6", 190f, 140f, 12f, c.sub); tx(l.first, 190f, 167f, 18f, c.txt, w = B); tx(l.second, 190f, 252f, 13.5f, c.acc, w = B) }
    }
    fun scale(s: ScaleStep, p: Float) { when (s) {
        ScaleStep.ON -> power((p * 1.15f).coerceAtMost(.9f), at(p, .62f, .78f))
        ScaleStep.ZERO -> {
            floor(); base(); val x = at(p, .04f, .22f); val y = at(p, .24f, .42f); val g = at(p, .46f, .6f); a.move(0f, mix(-250f, 0f, x)) { server() }; a.move(0f, mix(-200f, 0f, y)) { drip(0f, g) }; if (p > .44f && p < .6f) grounds(p - .44f)
            free(if (p > .8f) 0f else (if (x > .98f) 178f else 0f) + (if (y > .98f) 88.4f else 0f) + 15 * g, 0f, 0f); buttons(p, false, .72f, -1f); a.tap(p, .7f, 240f, 224f); a.chip(292f, 20f, "0부터 시작해요", at(p, .86f, .92f))
        }
        ScaleStep.POUR -> {
            floor(); base(); val on = p > .17f; val k = cl((p - .3f) / .56f); val u = at(p, .32f, .84f); val pouring = p > .3f && p < .86f
            server(.2f * at(p, .5f, 1f)); drip(u * .8f, 1f); if (p > .5f) stream(mix(58f, 48f, at(p, .5f, 1f))); kettle(at(p, .18f, .28f) * (1 - at(p, .88f, .96f))); if (pouring) water(mix(150f, 128f, u))
            free(60 * k, if (on) (p - .17f) * 19 else 0f, if (pouring) (at(p, .3f, .36f) * (1 - at(p, .82f, .86f)) * 5.4f + sin(p * 70) * .15f).coerceAtLeast(0f) else 0f); buttons(p, on, -1f, .1f); a.tap(p, .08f, 292f, 224f)
        }
        ScaleStep.END -> {
            floor(); base(); server(.8f); a.move(0f, mix(0f, -190f, at(p, .08f, .28f))) { drip(0f, 1f) }; free(if (p > .16f) 0f else 225f, 134f, 0f); buttons(p, p < .34f, -1f, -1f); val u = at(p, .4f, .56f)
            if (u > 0) a.move(0f, mix(270f, 0f, u)) {
                a.box(196f, 48f, 172f, 262f, c.card, 18f, line = c.line); tx("추출 완료", 210f, 74f, 13f, c.acc, 0f, B); tx("2:14", 210f, 102f, 22f, c.txt, 0f, B); tx("225.0g", 356f, 102f, 15f, c.txt, 1f, B); a.line(210f, 200f, 354f, 200f, c.line, 1f)
                a.d.clipRect(206f, 110f, 208 + 150 * at(p, .56f, .76f), 204f) { edge(c.water, 3f, 212f, 196f, 222f, 178f, 240f, 178f, 250f, 160f, 272f, 160f, 304f, 122f, 352f, 122f) }
                wide(210f, 216f, 144f, 36f, "기록 저장", true, 13.5f, k = 1 - .05f * at(p, .84f, .88f) * (1 - at(p, .9f, .95f))); a.tap(p, .8f, 330f, 238f)
            }
        }
        ScaleStep.SIMPLE -> {
            pickHere((p / .56f).coerceAtMost(1f)); val w = 45 * at(p, .66f, .9f); val r = w / 45; val ok = w >= 44.9f
            a.fade(at(p, .58f, .64f)) { disc(190f, 190f, 80f); dots(190f, 190f, 72.5f, r); tx("1/3 푸어", 190f, 160f, 12f, c.sub); tx(g1(w), 190f, 195f, 34f, c.txt); tx(if (ok) "딱 좋아요" else "${g1(45 - w)}g 더", 190f, 219f, 15f, if (ok) c.green else c.acc, w = B); tx("45g까지", 190f, 236f, 11.5f, c.sub) }
        }
        ScaleStep.DETAIL -> oneByOne(p)
    } }
}
