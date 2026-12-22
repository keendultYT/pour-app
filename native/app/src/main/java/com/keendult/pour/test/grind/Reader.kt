package com.keendult.pour.test.grind

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** 재는 방법. [key]는 웹 기록의 method */
enum class Method(val key: String, val title: String) { SHEET("sheet", "인쇄 시트"), COASTER("coaster", "DiFluid 코스터") }

/** 사진에서 결과를 낼 수 없음. 왜 그런지와 어떻게 할지 */
class GrindFail(val title: String, val how: String) : Exception(title)

/** 찍은 모양에 대해 알려 줄 것 */
enum class Tip { FEW, CLUMPED, BLUR, TILT, FAR, FAR_FINE, NO_SCALE, COIN_ONLY, NO_TOP_MARK, SMALL, NO_RING, SOFT_EDGE, NOT_ROUND }

/** 사진 한 장을 읽은 결과. [rgb]는 분석 칸만 잘라 편 그림이라 옆에 놓인 카드는 들어가지 않음 */
class Reading(
    val method: Method, val w: Int, val h: Int, val rgb: IntArray, val plane: Plane, val circle: Circle, val mmPerPx: Double, val found: Found, val line: Double?,
    /** 계산에 쓴 인쇄 크기 */ val scale: Double, val scaleBy: List<String>, /** 이번 사진에서 카드로 잰 인쇄 크기 */ val card: Double?, shape: List<Tip>, /** 마주 보는 변의 비율. 1 = 똑바로 */ val square: Double,
) {
    val umPerPx = mmPerPx * 1000
    /** 가루가 거의 없는 사진 (인쇄 크기만 등록) */
    val empty = found.grains.count { !it.edge }.let { it < 150 || found.grains.sumOf { g -> g.area } < PI * circle.r * circle.r * .006 }
    /** 서로 붙어 있던 가루의 부피 비율 */
    val stuck: Double
    /** 가장 흐린 곳이 가장 또렷한 곳보다 몇 배 번졌는지 */
    val blur: Double
    val tips: List<Tip>

    init {
        val inside = found.grains.filter { !it.edge }; val many = inside.groupingBy { it.group }.eachCount(); val v = { g: Grain -> g.dUm * g.dUm * g.dUm }
        val all = inside.sumOf(v); stuck = if (all > 0) inside.filter { many[it.group]!! > 1 || it.flags and Grain.CLUMP != 0 }.sumOf(v) / all else 0.0
        val bg = Backdrop.of(plane, circle); val cells = List(9) { ArrayList<Double>() }
        for (g in inside) {
            if (g.n < 30 || g.flags != 0) continue
            var top = 0.0; var dark = 255
            for (q in g.pix) { dark = min(dark, plane.at(q)); if (q >= w && q < w * h - w) top = max(top, hypot((plane.at(q + 1) - plane.at(q - 1)).toDouble(), (plane.at(q + w) - plane.at(q - w)).toDouble()) / 2) }
            if (top > 0) cells[min(2, (g.cy / h * 3).toInt()) * 3 + min(2, (g.cx / w * 3).toInt())] += (bg.at(g.cx, g.cy) - dark) / top
        }
        val m = cells.filter { it.size >= 8 }.map { median(it) }; blur = if (m.size >= 4) m.max() / m.min() else 1.0
        tips = buildList {
            if (inside.size < 150) add(Tip.FEW)
            if (stuck > STUCK) add(Tip.CLUMPED)
            if (blur > UNEVEN) add(Tip.BLUR)
            if (square < .9) add(Tip.TILT)
            if (umPerPx > 110) add(Tip.FAR) else if (umPerPx > 60) add(Tip.FAR_FINE)
            addAll(shape)
        }
    }
    companion object {
        /** 붙은 가루가 부피의 이만큼을 넘으면 알림. 사진 두 장으로 잡은 임시 기준 */
        const val STUCK = .25
        const val UNEVEN = 1.8
    }
}

object Reader {
    /** [cal] = 등록해 둔 인쇄 크기 */
    fun read(pic: Pic, method: Method, cal: Double?, small: Boolean = false): Reading = if (method == Method.SHEET) sheet(pic, cal, small) else coaster(pic, small)

    private fun sheet(pic: Pic, cal: Double?, small: Boolean): Reading {
        val g = pic.shrink(1600) { .3 * (it shr 16 and 255) + .59 * (it shr 8 and 255) + .11 * (it and 255) }
        val m = Sheet.marks(g) ?: throw GrindFail("시트의 검은 표식을 못 찾았어요", "네 귀퉁이의 검은 표식이 모두 나오게, 위에서 그림자 없이 다시 찍어 주세요.")
        val at = m.at.map { (it.first + .0) * pic.w / g.w to (it.second + .0) * pic.h / g.h }; val f = Sheet.Flat(Sheet.MARKS, at)
        val line = Sheet.ruler(pic, f)
        if (line < .5) throw GrindFail("시트를 바르게 읽지 못했어요", "검은 표식 네 개와 아래 눈금자가 다 나오게, 위에서 똑바로 다시 찍어 주세요.")
        fun side(i: Int) = at[i].let { a -> at[(i + 1) % 4].let { b -> hypot(b.first - a.first, b.second - a.second) } }
        val a = Sheet.area(pic, f, side(0) / 120) ?: throw GrindFail("분석 칸이 사진 밖에 있어요", "시트 전체가 다 나오게 다시 찍어 주세요.")
        val p = (if (m.turned) Sheet.printScale(pic, f) else null)?.takeIf { it.scale > .85 && it.scale < 1.15 }
        val shape = ArrayList<Tip>(); if (small) shape += Tip.SMALL; if (!m.turned) shape += Tip.NO_TOP_MARK
        val (scale, by) = when { p?.card == true -> p.scale to p.by; cal != null -> cal to listOf("등록값"); p != null -> { shape += Tip.COIN_ONLY; p.scale to p.by }; else -> { shape += Tip.NO_SCALE; 1.0 to emptyList() } }
        val per = scale / a.k; val c = a.circle
        return Reading(Method.SHEET, a.n, a.n, a.rgb, a.blue, c, per, GrindCore.analyze(a.blue, c, Backdrop.of(a.blue, c), per), line, scale, by, p?.takeIf { it.card }?.scale, shape, min(min(side(0), side(2)) / max(side(0), side(2)), min(side(1), side(3)) / max(side(1), side(3))))
    }

    private fun coaster(pic: Pic, small: Boolean): Reading {
        val low = pic.shrinkBlue(640); val s = low.w.toDouble() / pic.w; val d = GrindCore.findCoaster(low)
        if (d == null || d.c.r / s < .12 * min(pic.w, pic.h)) throw GrindFail("코스터를 못 찾았어요", "코스터 전체가 나오게, 코스터보다 어두운 바닥에서 다시 찍어 주세요.")
        val c = Circle(d.c.cx / s, d.c.cy / s, d.c.r / s); val pad = c.r * 1.06
        val x0 = max(0, floor(c.cx - pad).toInt()); val y0 = max(0, floor(c.cy - pad).toInt()); val w = min(pic.w, ceil(c.cx + pad).toInt()) - x0; val h = min(pic.h, ceil(c.cy + pad).toInt()) - y0
        val rgb = pic.read(x0, y0, w, h); val b = Plane(w, h, ByteArray(w * h) { rgb[it].toByte() }); val g = GrindCore.measureCoaster(b, Circle(c.cx - x0, c.cy - y0, c.r))
        val shape = ArrayList<Tip>(); if (small) shape += Tip.SMALL; if (!g.sharp) shape += Tip.SOFT_EDGE; if (!g.ring) shape += Tip.NO_RING; if (d.round < .95) shape += Tip.NOT_ROUND
        return Reading(Method.COASTER, w, h, rgb, b, g.circle, g.mmPerPx, GrindCore.analyze(b, g.circle, Backdrop.of(b, g.circle), g.mmPerPx), null, 1.0, emptyList(), null, shape, 1.0)
    }
}
