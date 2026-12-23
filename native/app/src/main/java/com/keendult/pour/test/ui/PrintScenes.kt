package com.keendult.pour.test.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.min

/** 라벨 프린터 안내 그림 (시안 mock/print-guide). 프린터는 특정 모델이 아닌 일반 모양 */
internal enum class PrintStep(override val ms: Int, override val title: String, override val text: String) : Step {
    LOAD(4800, "라벨을 끼우고 켜요", "님봇에 50×30이나 50×80 라벨을 끼우고 전원을 켜요. 폭이 좁은 프린터는 50×15나 40×12를 써요."),
    OPEN(4200, "라벨 창에서 '인쇄'", "소분 라벨이나 기록 라벨 창에서 '인쇄'를 눌러요. 프린터가 없으면 그림으로 저장해도 돼요."),
    PICK(4800, "내 프린터를 골라요", "가까이 있는 님봇이 저절로 나와요. 이름을 눌러 연결해요. 다음부터는 고르지 않아도 돼요."),
    CHECK(5000, "라벨 크기와 진하기를 봐요", "끼운 라벨이 화면의 크기와 같은지 봐 주세요. 글씨가 흐리면 진하기를 올려요."),
    RUN(5600, "번호를 보고 붙여요", "소분 라벨은 봉지마다 번호가 달라요. 뽑는 중에 창을 닫아도 끝까지 뽑아요."),
    REST(4600, "멈추면 남은 것만 이어서", "라벨이 떨어지거나 연결이 끊겨도 뽑은 장수를 기억해요. 남은 것만 이어서 뽑아요.");
    override fun paint(a: Art, p: Float) = Prints(a).draw(this, p)
}
private val LIT = Color(0xFF34D399); private val STOPPED = Color(0xFFEF4444); private val SLOT = Color(0xFF0C0F13)

private class Prints(val a: Art) {
    val c = a.c; val t = Tint(a)
    fun floor() = a.box(0f, 266f, 380f, 26f, t.desk)
    fun label(x: Float, y: Float, n: Int, k: Float = 1f) = a.move(x, y, k = k) {
        a.box(-50f, -30f, 100f, 60f, Color.White, 2f, line = c.line); a.move(-45f, -25f, k = 32f / 11) { a.path(CODE, INK) }
        a.box(-6f, -21f, 46f, 6f, INK); a.box(-6f, -9f, 34f, 4f, INK); a.text("18.0g", -6f, 20f, 14f, INK, 0f, FontWeight.Bold); a.text("${n}번", -45f, 22f, 14f, INK, 0f, FontWeight.Bold)
    }
    /** [open] 뚜껑 0~1 · [roll] 라벨 롤의 자리 */
    fun printer(x: Float, y: Float, led: Color? = null, open: Float = 0f, roll: Float? = null, k: Float = 1f) = a.move(x, y, k = k) {
        if (roll != null) a.move(0f, roll) { a.box(-44f, -34f, 88f, 56f, Color.White, 6f, line = c.line); for (v in listOf(-20f, -6f, 8f)) a.line(-43f, v, 43f, v, c.line, 1.5f) }
        a.move(0f, -6 * open, -68 * open, -70f, -92f) { a.box(-74f, -104f, 148f, 18f, t.met2, 8f) }
        a.box(-74f, -90f, 148f, 90f, t.met, 16f); a.box(-54f, -30f, 108f, 8f, SLOT, 4f); a.dot(56f, -66f, 5.5f, led ?: Color(0xFF8A939D))
    }
    fun phone(x: Float) { a.box(x - 92, 12f, 184f, 320f, PLATE, 24f); a.box(x - 85, 20f, 170f, 320f, c.card, 16f) }
    fun button(x: Float, y: Float, w: Float, s: String, main: Boolean = true) { a.box(x, y, w, 38f, if (main) c.btn else c.card, 10f, line = if (main) null else c.line); a.text(s, x + w / 2, y + 24, 13f, if (main) c.btnInk else c.txt) }
    fun name(s: String, x: Float) = a.text(s, x, 52f, 15f, c.txt, 0f)
    val soft = c.acc.copy(alpha = .1f).compositeOver(c.card)
    fun draw(s: PrintStep, p: Float) { when (s) {
        PrintStep.LOAD -> {
            floor(); printer(190f, 266f, if (p > .76f) LIT else null, at(p, .05f, .2f) * (1 - at(p, .56f, .7f)), if (p in .2f.. .56f) mix(-190f, -74f, at(p, .24f, .5f)) else null)
            a.tap(p, .76f, 246f, 200f); a.chip(190f, 96f, "켜졌어요", at(p, .82f, .88f))
        }
        PrintStep.OPEN -> {
            phone(190f); name("소분 라벨", 118f); a.box(118f, 66f, 144f, 104f, c.well, 12f); label(190f, 118f, 1, 1.15f); a.text("3장", 190f, 194f, 13f, c.sub)
            button(118f, 214f, 68f, "그림 저장", false); button(194f, 214f, 68f, "인쇄"); a.tap(p, .5f, 228f, 234f)
        }
        PrintStep.PICK -> {
            val ok = p > .62f; floor(); phone(112f); name("프린터 고르기", 42f); a.fade(1 - at(p, .13f, .18f)) { a.text("찾는 중이에요", 112f, 110f, 13f, c.sub) }
            a.fade(at(p, .2f, .3f)) { a.box(36f, 70f, 152f, 50f, if (ok) soft else c.card, 12f, line = if (ok) c.acc else c.line); a.text("B21", 50f, 100f, 15f, c.txt, 0f); a.text(if (ok) "연결됨" else "연결", 176f, 100f, 13f, c.acc, 1f) }
            printer(288f, 266f, if (ok || p * 12 % 1 > .5f) LIT else null, k = .92f); a.tap(p, .5f, 160f, 96f); a.chip(288f, 130f, "연결됐어요", at(p, .66f, .74f))
        }
        PrintStep.CHECK -> {
            val hits = listOf(.4f, .6f); val n = 3 + hits.count { p > it }; phone(190f); name("인쇄", 118f)
            a.text("라벨", 118f, 86f, 13f, c.txt, 0f); a.text("50 × 30mm", 262f, 86f, 13f, c.txt, 1f); a.box(118f, 100f, 144f, 1f, c.line)
            a.text("진하기", 118f, 126f, 13f, c.txt, 0f); a.text("−", 200f, 127f, 17f, c.txt); a.text("$n", 224f, 126f, 15f, c.acc); a.text("+", 252f, 127f, 17f, c.txt); a.box(118f, 142f, 144f, 1f, c.line)
            a.fade(.55f + .15f * (n - 2)) { label(190f, 188f, 1) }; button(118f, 232f, 144f, "3장 인쇄"); hits.forEach { if (p > it - .08f && p < it + .12f) a.tap(p, it, 252f, 121f) }; a.tap(p, .84f, 190f, 252f)
        }
        PrintStep.RUN -> {
            floor(); val n = min(3, (p / .27f).toInt() + 1); val from = (n - 1) * .27f; val out = p < from + .2f && p <= .81f
            listOf(62f, 178f, 294f).forEachIndexed { i, x -> if (p > i * .27f + .2f) { val q = at(p, i * .27f + .2f, i * .27f + .3f); label(mix(294f, x, q), mix(196f, 232f, q), i + 1) } }
            if (out) a.d.clipRect(0f, 144f, 380f, 292f) { label(294f, mix(112f, 196f, ((p - from) / .2f).coerceIn(0f, 1f)), n) }
            printer(294f, 170f, LIT); a.box(26f, 26f, 72f, 34f, PLATE, 17f); a.text("${if (out) n - 1 else n}/3장", 62f, 49f, 15f, Color.White)
        }
        PrintStep.REST -> {
            val ok = p > .6f; floor(); phone(112f); name(if (ok) "인쇄 중" else "인쇄가 멈췄어요", 42f)
            if (ok) { a.text("${if (p > .9f) 3 else if (p > .76f) 2 else 1}/3장", 112f, 130f, 28f, c.txt); a.box(42f, 150f, 140f, 8f, c.line, 4f); a.box(42f, 150f, 140 * mix(1 / 3f, 1f, at(p, .62f, .92f)), 8f, c.btn, 4f) }
            else { a.box(36f, 68f, 152f, 84f, c.card, 12f, line = c.acc); a.text("라벨이 떨어졌어요", 48f, 94f, 13f, c.acc, 0f); a.text("1장은 뽑았고", 48f, 116f, 12.5f, c.txt, 0f, FontWeight.Medium); a.text("2장이 남았어요", 48f, 135f, 12.5f, c.txt, 0f, FontWeight.Medium); button(42f, 214f, 140f, "남은 2장 이어서") }
            printer(288f, 266f, if (ok) LIT else STOPPED, k = .92f); a.tap(p, .5f, 112f, 234f)
        }
    } }
}
