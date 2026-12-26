package com.keendult.pour.test.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** 듀얼 저울 · 소분 안내 그림 (시안 mock/guides). 자리는 380×292 */
internal class Tint(a: Art) {
    val met = if (a.dark) Color(0xFF59636F) else Color(0xFF2A3038); val met2 = if (a.dark) Color(0xFF78838F) else Color(0xFF46505C)
    val glass = if (a.dark) Color(0xFF7F90A2) else Color(0xFF9FB0C0); val tray = if (a.dark) Color(0xFF98A3AF) else Color(0xFF8D97A3)
    val film = if (a.dark) Color(0xFF3A444E) else Color(0xFFF1F4F6); val desk = if (a.dark) Color(0xFF1B2127) else Color(0xFFC6C9CC)
}
internal val COFFEE = Color(0xFF7A3D12); internal val GRAIN = Color(0xFF3A2618); private val BEAN = Color(0xFF5A341A); private val ON = Color(0xFF34D399); private val OFF = Color(0xFF8D97A3); private val CUP = Color(0xFFF0B44A)
internal fun g1(v: Float) = "%.1f".format(java.util.Locale.US, v)
internal fun Path.at(vararg p: Float) { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }

// ---------- 저울 두 대: 옆에서 본 모습 ----------
internal enum class DualStep(override val ms: Int, override val title: String, override val text: String) : Step {
    LOW(3800, "늘 쓰던 저울을 맨 아래에", "저울을 켜면 저절로 연결돼요. 그 위에 드리퍼 스탠드를 통째로 올려요."),
    CUP(4400, "서버 밑에 하나 더", "다른 저울을 스탠드 위, 서버 밑에 넣어요. 아래 저울이 전부를 받치는 모양이에요."),
    PICK(4400, "컵 저울을 골라요", "저울 화면의 '＋ 컵 저울'을 누르고 서버 밑 저울을 골라요. 컵 저울은 쓸 때마다 직접 골라요."),
    CHECK(4600, "맞게 골랐는지 눌러 봐요", "'컵 저울이 맞는지 확인'을 열고 아래 저울 판을 살짝 눌러요. 아래 숫자만 움직이면 맞아요."),
    POUR(6000, "물과 커피를 따로 측정해요", "파랑은 부은 물, 노랑은 서버에 내려온 커피예요. 목표 커피액을 정해 두면 닿을 때 진동으로 알려 줘요."),
    END(4200, "드리퍼를 들면 끝나요", "커피가 다 내려오면 드리퍼를 들어 빼요. 2초쯤 뒤 추출이 끝나고 커피 무게도 같이 기록돼요.");
    override fun paint(a: Art, p: Float) = Dual(a).draw(this, p)
}

private class Dual(val a: Art) {
    val c = a.c; val t = Tint(a)
    fun floor() = a.box(0f, 266f, 380f, 26f, t.desk)
    fun low(on: Boolean = true) { a.box(22f, 244f, 196f, 22f, t.met, 6f); a.dot(204f, 255f, 4f, if (on) ON else OFF) }
    fun stand() { a.box(34f, 236f, 172f, 8f, t.tray, 3f); a.box(190f, 84f, 9f, 154f, t.tray, 3f); a.box(70f, 84f, 129f, 8f, t.tray, 3f) }
    fun cup(on: Boolean = true) { a.box(64f, 218f, 112f, 18f, t.met2, 5f); a.dot(164f, 227f, 3.6f, if (on) CUP else OFF) }
    fun server(q: Float = 0f) {
        if (q > 0) { val y = mix(214f, 170f, q); val w = mix(40f, 26f, (214 - y) / 56); a.fill(COFFEE) { at(80f, 214f, 160f, 214f, 120 + w, y, 120 - w, y); close() } }
        a.edge(t.glass, 4f) { moveTo(94f, 152f); lineTo(78f, 208f); quadraticTo(77f, 217f, 86f, 217f); lineTo(154f, 217f); quadraticTo(163f, 217f, 162f, 208f); lineTo(146f, 152f) }
    }
    fun drip(wet: Float = 0f) {
        val body: Path.() -> Unit = { at(80f, 60f, 160f, 60f, 131f, 112f, 109f, 112f); close() }
        a.fill(c.card, f = body); a.edge(t.glass, 4f, body)
        if (wet > 0) { val w = mix(19f, 34f, wet); val y = mix(94f, 68f, wet); a.fill(Color(0xFF8A5A34)) { at(120 - w, y, 120 + w, y, 128f, 109f, 112f, 109f); close() } }
        a.fill(GRAIN) { at(101f, 94f, 139f, 94f, 129f, 110f, 111f, 110f); close() }; a.box(111f, 112f, 18f, 9f, t.glass, 2f)
    }
    fun read(cup: Float, low: Float, hot: Boolean = false) = listOf(Triple(cup, "컵 저울", c.amber) to 92f, Triple(low, "아래 저울", c.water) to 170f).forEachIndexed { i, (v, y) ->
        a.box(238f, y - 34, 126f, 66f, c.card, 12f, line = if (hot && i == 1) c.acc else null, lw = 2f)
        a.text(v.second, 250f, y - 14, 12f, c.sub, 0f, FontWeight.Medium); a.text(g1(v.first), 340f, y + 17, 27f, v.third, 1f); a.text("g", 344f, y + 17, 13f, c.sub, 0f, FontWeight.Medium)
    }
    fun draw(s: DualStep, p: Float) { if (s != DualStep.PICK) floor(); when (s) {
        DualStep.LOW -> { a.move(mix(-240f, 0f, at(p, .04f, .24f)), 0f) { low(p > .32f) }; a.move(0f, mix(-260f, 0f, at(p, .46f, .74f))) { stand() }; a.chip(300f, 150f, "연결됐어요", at(p, .32f, .4f)) }
        DualStep.CUP -> {
            low(); a.move(mix(-190f, 0f, at(p, .06f, .28f)), 0f) { cup(false) }; a.move(mix(-190f, 0f, at(p, .32f, .52f)), 0f) { server() }; stand(); a.move(0f, mix(-130f, 0f, at(p, .58f, .8f))) { drip() }
            a.fade(at(p, .82f, .9f)) { a.text("컵 저울", 236f, 232f, 14f, c.amber, 0f); a.text("아래 저울", 236f, 260f, 14f, c.water, 0f) }
        }
        DualStep.PICK -> {
            val u = at(p, .26f, .4f) * (1 - at(p, .66f, .76f)); val on = p > .7f
            a.box(70f, 16f, 240f, 300f, c.bg, 22f, line = c.line); a.d.bloom("BLOOM", 90f, 36f, .14f, c.txt, c.txt, c.bg); a.box(190f, 34f, 108f, if (on) 42f else 32f, c.card, 16f, line = c.line)
            if (on) { a.dot(204f, 47f, 4f, c.amber); a.text("Bookoo", 214f, 51f, 11.5f, c.txt, 0f); a.dot(204f, 64f, 4f, c.green); a.text("Basic 3 Link", 214f, 68f, 11.5f, c.txt, 0f) } else { a.dot(204f, 50f, 4f, c.green); a.text("Basic 3 Link", 214f, 54f, 11.5f, c.txt, 0f) }
            listOf(5f, 8f, 11f).forEachIndexed { i, x -> a.box(90f + i * 6, 104f - x, 4f, x, c.sub.copy(alpha = .5f), 2f) }; a.text("레시피 고르기", 112f, 102f, 13f, c.acc, 0f); if (!on) a.text("+ 컵 저울", 294f, 102f, 13f, c.txt, 1f)
            a.dot(190f, 206f, 78f, c.disc); a.ring(190f, 206f, 78f, c.line, 1f); if (on) a.text("듀얼 모드", 190f, 212f, 20f, c.txt) else a.text("0.0", 190f, 220f, 40f, c.txt)
            a.tap(p, .2f, 268f, 98f)
            if (u > 0) { a.move(0f, mix(170f, 0f, u)) { a.box(80f, 142f, 220f, 170f, c.card, 18f, line = c.line); a.text("컵 저울 고르기", 98f, 172f, 15f, c.txt, 0f); a.box(92f, 190f, 196f, 48f, c.well, 10f); a.text("Bookoo", 106f, 212f, 14f, c.txt, 0f); a.text("새 저울", 106f, 229f, 11f, c.sub, 0f, FontWeight.Medium) }; a.tap(p, .56f, 190f, 214f) }
        }
        DualStep.CHECK -> {
            val h = at(p, .12f, .32f) * (1 - at(p, .72f, .88f)); val v = at(p, .32f, .42f) * (1 - at(p, .7f, .78f))
            low(); stand(); cup(); server(); drip(); read(0f, 9.4f * v, v > .5f)
            a.move(mix(-30f, 0f, h), mix(-26f, 4 * v, h)) { a.fade(h) { a.line(-14f, 120f, 28f, 230f, Color(0xFFA8744F), 27f); a.line(-14f, 120f, 28f, 230f, Color(0xFFE8B48F), 23f); a.line(23f, 223f, 29f, 235f, Color(0xFFF8DCC8), 11f) } }
            a.chip(301f, 232f, "맞아요", at(p, .46f, .54f))
        }
        DualStep.POUR -> {
            val w = 225 * ((p - .08f) / .5f).coerceIn(0f, 1f); val q = 195 * ((p - .2f) / .66f).coerceIn(0f, 1f).pow(1.25f); val bed = ((w - q) / 90).coerceIn(0f, 1f)
            low(); stand(); cup(); server(q / 195); if (p > .2f && p < .9f) a.box(118.5f, 120f, 3f, mix(94f, 50f, q / 195), COFFEE); drip(bed)
            if (p > .08f && p < .58f) a.edge(c.water, 5f) { moveTo(186f, 6f); quadraticTo(124f, 8f, 120f, mix(92f, 70f, bed)) }
            read(q, w)
        }
        DualStep.END -> { low(); stand(); cup(); server(1f); a.move(mix(0f, -230f, at(p, .3f, .6f)), mix(0f, -46f, at(p, .14f, .34f))) { drip(.05f) }; read(195f, 225f); a.chip(301f, 232f, "추출 완료", at(p, .74f, .82f)) }
    } }
}

// ---------- 소분 ----------
internal enum class PortionStep(override val ms: Int, override val title: String, override val text: String) : Step {
    SET(4200, "얼마씩 나눌지 정해요", "상온, 냉동, 선물 가운데 고르고, 한 개 무게와 개수를 맞춰요."),
    TRAY(3600, "빈 트레이를 올려요", "비닐이나 용기 말고 원두 트레이로 측정해요. 올리고 멈추면 저절로 0이 돼요."),
    FILL(4800, "원두를 담아요", "목표 무게에서 멈추면 저절로 기록돼요. 많이 넘으면 조금 덜라고 알려 줘요."),
    BAG(4800, "소분 비닐이나 용기에 담아요", "트레이를 들어 붓고 다시 올려요. 0이 되면 다음 차례예요. 이렇게 반복해요."),
    LABEL(4200, "라벨을 붙여요", "다 담으면 라벨 창이 바로 떠요. 프린터로 뽑거나 그림으로 저장해서 붙여요."),
    SCAN(4600, "쓸 때 QR을 찍어요", "원두 고르기에서 '소분 QR 촬영'을 누르고 라벨을 비춰요. 추출이 기록되면 그 소분이 빠져요.");
    override fun paint(a: Art, p: Float) = Portion(a).draw(this, p)
}
private class Seed(val x: Float, val y: Float, val r: Float, val u: Float)
private val rnd = java.util.Random(7)
/** 트레이 위에 쌓인 원두: 아래 줄부터 */
private val HEAP = (0..3).flatMap { k -> val n = 11 - k * 2.6f; val m = ceil(n).toInt(); val w = 54f - k * 13; (0 until m).map { i -> Seed(-w + i * (w * 2 / max(1, m - 1)) + (rnd.nextFloat() - .5f) * 4, 1f - k * 7 + (rnd.nextFloat() - .5f) * 2, rnd.nextFloat() * 180, rnd.nextFloat()) } }
/** QR처럼 보이는 무늬 (읽히지 않음) */
internal val CODE = Path().apply {
    fun eye(x: Int, y: Int): Boolean? = if (x in 0..3 && y in 0..3) x % 3 == 0 || y % 3 == 0 else null
    for (y in 0..10) for (x in 0..10) if (eye(x, y) ?: eye(x - 7, y) ?: eye(x, y - 7) ?: rnd.nextBoolean()) addRect(Rect(Offset(x.toFloat(), y.toFloat()), Size(1.03f, 1.03f)))
}

private class Portion(val a: Art) {
    val c = a.c; val t = Tint(a)
    fun floor() = a.box(0f, 266f, 380f, 26f, t.desk)
    fun bean(x: Float, y: Float, r: Float) = a.move(x, y, r) { a.fill(BEAN) { addOval(Rect(-7f, -4.8f, 7f, 4.8f)) }; a.edge(Color(0xFF2E1A0D), 1.2f) { moveTo(-6f, 0f); quadraticTo(0f, -2f, 6f, 0f) } }
    fun deck(v: Float) { a.box(96f, 212f, 188f, 54f, t.met, 10f); a.box(110f, 204f, 160f, 8f, t.met2, 3f); a.box(136f, 222f, 108f, 36f, Color(0xFF0C0F13), 8f); a.text(g1(v), 190f, 248f, 24f, Color.White) }
    fun tray(n: Int = 0) { HEAP.take(n).forEach { bean(190 + it.x * .98f, 179 + it.y, it.r) }; a.fill(t.tray) { at(118f, 182f, 262f, 182f, 250f, 203f, 130f, 203f); close() } }
    fun tag() { a.box(-28f, -18f, 56f, 36f, Color.White, 2f); a.move(-25f, -15f, k = 20f / 11) { a.path(CODE, INK) }; a.box(0f, -13f, 24f, 4f, INK); a.box(0f, -5f, 18f, 3f, INK); a.text("18.0g", 0f, 11f, 9f, INK, 0f, FontWeight.Bold) }
    /** 안이 비치는 지퍼 비닐 */
    fun bag(x: Float, y: Float, full: Float = 0f, tag: Float = 0f, k: Float = 1f) = a.move(x, y, k = k) {
        a.box(-36f, -88f, 72f, 88f, t.film, 6f)
        if (full > 0) a.fill(BEAN) { at(-33f, -60 * full, -18f, -63 * full, 4f, -59 * full, 20f, -63 * full, 33f, -59 * full, 33f, -6f); quadraticTo(33f, -3f, 29f, -3f); lineTo(-29f, -3f); quadraticTo(-33f, -3f, -33f, -6f); close() }
        a.box(-36f, -88f, 72f, 88f, Color.Transparent, 6f, line = t.glass, lw = 2.4f); a.line(-32f, -77f, 32f, -77f, c.water, 3f)
        a.fade(tag) { a.move(0f, -33f) { tag() } }
    }
    /** 뚜껑 있는 소분 용기 */
    fun jar(x: Float, y: Float, k: Float = .8f) = a.move(x, y, k = k) {
        a.box(-34f, -70f, 68f, 70f, t.film, 9f); a.box(-31f, -58f, 62f, 55f, BEAN, 6f); a.box(-34f, -70f, 68f, 70f, Color.Transparent, 9f, line = t.glass, lw = 2.4f); a.box(-37f, -84f, 74f, 15f, t.met2, 4f)
        a.move(0f, -31f) { tag() }
    }
    fun step(x: Float, name: String, v: String) { a.box(x, 112f, 150f, 50f, c.well, 12f); a.text("−", x + 22, 144f, 20f, c.txt); a.text(v, x + 75, 144f, 18f, c.txt); a.text("+", x + 128, 144f, 20f, c.txt); a.text(name, x + 2, 103f, 12.5f, c.sub, 0f, FontWeight.Medium) }
    fun draw(s: PortionStep, p: Float) { if (s != PortionStep.SET) floor(); when (s) {
        PortionStep.SET -> {
            val hits = listOf(.34f, .44f, .54f, .64f); val n = 1 + hits.count { p > it }
            a.box(18f, 16f, 344f, 300f, c.card, 20f); a.box(34f, 34f, 64f, 38f, c.acc.copy(alpha = .1f), 19f, line = c.acc, lw = 1.5f); a.text("상온", 66f, 58f, 14f, c.acc); a.box(108f, 34f, 64f, 38f, c.card, 19f, line = c.line); a.text("냉동", 140f, 58f, 14f, c.txt); a.box(182f, 34f, 64f, 38f, c.card, 19f, line = c.line); a.text("선물", 214f, 58f, 14f, c.txt)
            step(34f, "한 개", "18g"); step(196f, "개수", "${n}개"); a.box(34f, 186f, 312f, 74f, c.well, 12f)
            a.text("소분할 양", 50f, 212f, 12.5f, c.sub, 0f, FontWeight.Medium); a.text("${18 * n}g", 50f, 240f, 21f, c.txt, 0f); a.text("상온에 남는 양", 330f, 212f, 12.5f, c.sub, 1f, FontWeight.Medium); a.text("${200 - 18 * n}g", 330f, 240f, 21f, c.txt, 1f)
            a.tap(p, hits.minBy { abs(p - it) }, 324f, 137f)
        }
        PortionStep.TRAY -> { deck(if (p in .36f.. .64f) 84.2f * at(p, .36f, .44f) else 0f); a.move(0f, mix(-210f, 0f, at(p, .08f, .38f))) { tray() }; a.chip(190f, 120f, "저절로 0", at(p, .66f, .74f)) }
        PortionStep.FILL -> {
            val q = ((p - .06f) / .6f).coerceIn(0f, 1f); deck(18 * q); tray((q * HEAP.size).toInt())
            if (q < 1) for (i in 0..4) { val u = (p * 9 + i / 5f) % 1; bean(190 + sin(i * 2.4f) * 20, mix(-10f, 166f, u * u), i * 50 + u * 200) }
            a.chip(190f, 110f, "1번 18.0g 기록", at(p, .78f, .86f))
        }
        PortionStep.BAG -> {
            val e = at(p, .62f, .84f); val up = at(p, .06f, .28f) * (1 - e); val q = ((p - .4f) / .18f).coerceIn(0f, 1f); val turn = 34 * at(p, .3f, .42f) * (1 - at(p, .6f, .7f))
            a.move(-72f, 0f) { deck(if (p < .1f) 18f else 0f) }; bag(306f, 266f, q)
            if (q > 0 && q < 1) HEAP.take(9).forEach { val u = (p * 14 + it.u * 3) % 1; bean(306 + it.x * .2f, mix(150f, 196f, u), it.r + u * 160) }
            a.move(68 * up - 72, -92 * up, turn, 190f, 192f) { tray((HEAP.size * (1 - q)).roundToInt()) }; a.chip(118f, 92f, "다음은 2번", at(p, .86f, .93f))
        }
        PortionStep.LABEL -> {
            val m = at(p, .34f, .52f); a.box(108f, 226f, 10f, 22f, Color(0xFF0C0F13), 2f)
            bag(168f, 266f, 1f, k = .8f); a.move(mix(mix(62f, 132f, at(p, .06f, .3f)), 168f, m), mix(237f, 232.4f, m), k = mix(1f, .8f, m)) { tag() }; a.box(18f, 204f, 96f, 62f, t.met, 10f)
            a.fade(at(p, .58f, .66f)) { jar(236f, 266f) }; a.fade(at(p, .65f, .73f)) { bag(304f, 266f, 1f, 1f, .8f) }
            a.fade(at(p, .8f, .9f)) { for (r in 0..2) a.move(236f, 122f, r * 60f) { a.edge(c.water, 5f) { at(0f, -30f, 0f, 30f); at(-8f, -26f, 0f, -18f, 8f, -26f); at(-8f, 26f, 0f, 18f, 8f, 26f) } } }
        }
        PortionStep.SCAN -> {
            val ok = p > .44f; val x = mix(300f, 190f, at(p, .04f, .3f)); bag(190f, 262f, 1f, 1f, 2.1f)
            a.box(x - 86, 14f, 172f, 320f, PLATE, 24f); a.d.clipRect(x - 78, 24f, x + 78, 304f) { a.box(0f, 0f, 380f, 292f, c.well); bag(190f, 256f, 1f, 1f, 2.2f) }
            a.edge(if (ok) ON else Color.White, 5f) { for ((l, y, k) in listOf(Triple(-68f, 98f, 18f), Triple(68f, 98f, 18f), Triple(68f, 210f, -18f), Triple(-68f, 210f, -18f))) at(x + l, y + k, x + l, y, x + l - 18 * (l / 68), y) }
            a.chip(190f, 52f, "1번 18g 골랐어요", at(p, .5f, .58f))
        }
    } }
}
