package com.keendult.pour.test.widget

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.keendult.pour.test.Go
import com.keendult.pour.test.MainActivity
import com.keendult.pour.test.PourApp
import com.keendult.pour.test.R
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.St
import com.keendult.pour.test.data.bestWay
import com.keendult.pour.test.data.doses
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.nearDay
import com.keendult.pour.test.data.todayBean
import com.keendult.pour.test.data.clock
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** 홈 화면 위젯 셋 (시안 mock/widgets의 1 · 3 · 4). 날짜가 바뀌면 며칠째도 바뀌므로 세 시간마다, 원두·기록이 바뀌면 바로 고침 */
suspend fun updateWidgets(c: Context) { PourWidget().updateAll(c); BeanWidget().updateAll(c); TodayWidget().updateAll(c) }

abstract class HomeWidget(private val body: @Composable (List<Bean>, List<Record>) -> Unit) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as PourApp
        app.records.load(); app.shelf.load()
        provideContent { val beans by app.shelf.beans.collectAsState(); val recs by app.records.list.collectAsState(); body(beans, recs) }
    }
}

/** 저울 바로 열기. 전부터 있던 위젯이라 이름을 바꾸지 않음 (홈 화면에 놓아 둔 것이 사라짐) */
class PourWidget : HomeWidget({ _, r -> ScaleBody(r.firstOrNull()) })
class BeanWidget : HomeWidget({ b, r -> BeanBody(b, r) })
class TodayWidget : HomeWidget({ b, r -> TodayBody(b, r) })
class PourWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = PourWidget() }
class BeanWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = BeanWidget() }
class TodayWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TodayWidget() }

private val txt = ColorProvider(Color(0xFF0A0C0F), Color(0xFFEEF1F5))
private val sub = ColorProvider(Color(0xFF2B323C), Color(0xFFC6CED9))
private val green = ColorProvider(Color(0xFF047857), Color(0xFF34D399))
private val off = ColorProvider(Color(0xFFD5D9DE), Color(0xFF353C45))
private val orange = ColorProvider(Color(0xFFFF8A1F), Color(0xFFFF8A1F))
private val ink = ColorProvider(Color(0xFF14171C), Color(0xFF14171C))

/** 폰의 글자 크기는 1.15배까지만 따라감. 위젯은 칸 크기가 정해져 있어 더 키우면 잘림 */
private fun fit(size: Float) = (size * min(1f, 1.15f / Resources.getSystem().configuration.fontScale)).sp
private fun style(c: ColorProvider, size: Float, bold: FontWeight = FontWeight.Normal, align: TextAlign? = null) = TextStyle(c, fit(size), bold, textAlign = align)

@Composable
private fun open(at: String, id: String = ""): Action =
    actionStartActivity(Go(at, id).into(Intent(LocalContext.current, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)))

private fun card(tap: Action, pad: Dp, tall: Dp = pad) = GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.w_card)).clickable(tap).padding(horizontal = pad, vertical = tall)

@Composable
private fun Logo(size: Int) = Image(ImageProvider(R.drawable.w_logo), "더블블룸", GlanceModifier.size(size.dp))

// ---------- 저울 바로 열기 ----------
@Composable
fun ScaleBody(last: Record?) {
    val size = LocalSize.current; val tap = open(Go.SCALE)
    if (size.width < 170.dp) Column(card(tap, 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        val tall = size.height >= 90.dp
        Logo(if (tall) 48 else 40)
        if (tall) { Spacer(GlanceModifier.height(6.dp)); Text("저울 열기", style = style(txt, 13f, FontWeight.Medium), maxLines = 1) }
    } else Row(card(tap, if (size.width < 200.dp) 11.dp else 14.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(if (size.height < 76.dp) 40 else 52)
        Spacer(GlanceModifier.width(if (size.width < 200.dp) 9.dp else 12.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text("저울 열기", style = style(txt, if (size.height < 76.dp) 15.5f else 17f, FontWeight.Bold), maxLines = 1)
            Text(last?.let { "${nearDay(it.date)} ${it.poured.roundToInt()}g" + if (it.seconds > 0) " · ${clock(it.seconds)}" else "" } ?: "누르면 저울 화면이 열려요", style = style(sub, 12.5f), maxLines = 1)
        }
    }
}

// ---------- 원두 계기판 ----------
private const val DOTS = 40

/** 점 링의 한 색. 색은 위젯에서 입힘 (밝은·어두운 화면을 저절로 따라감) */
private fun dots(on: (Int) -> Boolean, big: Boolean = false): Bitmap {
    val px = 320; val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
    for (i in 0 until DOTS) if (on(i)) { val a = i * 2 * PI / DOTS - PI / 2; c.drawCircle((px / 2 + px * .44 * cos(a)).toFloat(), (px / 2 + px * .44 * sin(a)).toFloat(), px * if (big) .044f else .02f, p) }
    return b
}

@Composable
private fun Ring(b: Bean, size: Dp) {
    val now = if (b.roast == null) -1 else (b.age() * DOTS / b.peak.coerceAtLeast(1)).coerceAtMost(DOTS - 1)
    val rest = if (b.roast == null) 0 else (b.rest * DOTS / b.peak.coerceAtLeast(1)).coerceIn(0, DOTS)
    val old = b.status() == St.OLD
    val m = GlanceModifier.size(size)
    Image(ImageProvider(dots({ it != now && (old || it < rest) })), null, m, colorFilter = ColorFilter.tint(off))
    if (!old) Image(ImageProvider(dots({ it != now && it >= rest })), null, m, colorFilter = ColorFilter.tint(green))
    if (now >= 0) Image(ImageProvider(dots({ it == now }, true)), null, m, colorFilter = ColorFilter.tint(orange))
}

/** 원두 화면과 같은 셈 */
private fun left(b: Bean, n: Int) = "${b.left.n()}g" + n.let { if (it > 0) " · ${it}잔" else "" }

@Composable
fun BeanBody(beans: List<Bean>, recs: List<Record> = emptyList()) {
    val b = todayBean(beans); val cups = b?.cups(doses(recs)[b.id]) ?: 0
    if (b == null) { Column(card(open(Go.BEANS), 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(44); Spacer(GlanceModifier.height(8.dp))
        Text(if (beans.isEmpty()) "원두를 등록하면\n며칠째인지 보여요" else "지금 꺼내 둔\n원두가 없어요", style = style(sub, 12.5f, align = TextAlign.Center), maxLines = 2)
    }; return }
    val s = LocalSize.current; val ring = min(s.width.value - 16, s.height.value - 16 - 29).coerceAtLeast(40f)
    Column(card(open(Go.BEANS, b.id), 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(GlanceModifier.size(ring.dp).semantics { contentDescription = "${b.label}, ${b.days()}, ${left(b, cups)}" }, Alignment.Center) {
            Ring(b, ring.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val (big, unit) = if (b.roast == null) b.left.roundToInt().toString() to "g" else b.age().toString() to "일째"
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(big, style = style(txt, ring * .24f, FontWeight.Bold), maxLines = 1)
                    Text(unit, GlanceModifier.padding(start = 1.dp, bottom = (ring * .03f).dp), style(txt, ring * .115f, FontWeight.Medium), maxLines = 1)
                }
                if (ring >= 96) Text(
                    when { b.roast == null -> if (cups > 0) "${cups}잔" else "날짜 없음"; b.status() == St.RESTING -> "${b.rest - b.age()}일 뒤 좋아요"; else -> left(b, cups) },
                    style = style(sub, (ring * .092f).coerceIn(10f, 14f)), maxLines = 1,
                )
            }
        }
        Text(b.label, GlanceModifier.fillMaxWidth().padding(top = 4.dp), style(txt, 13f, FontWeight.Medium, TextAlign.Center), maxLines = 1)
    }
}

// ---------- 오늘의 한 잔 ----------
@Composable
fun TodayBody(beans: List<Bean>, recs: List<Record>) {
    val b = todayBean(beans); val h = LocalSize.current.height; val slim = LocalSize.current.width < 290.dp
    Column(card(open(Go.BEANS, b?.id.orEmpty()), 14.dp, if (h < 130.dp) 9.dp else 14.dp)) {
        if (b == null) {
            Text("오늘의 한 잔", style = style(sub, 12.5f), maxLines = 1)
            Text(if (beans.isEmpty()) "아직 등록한 원두가 없어요" else "지금 꺼내 둔 원두가 없어요", style = style(txt, 18f, FontWeight.Bold), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("원두를 등록하면 마시기 좋은 것부터 보여요", GlanceModifier.defaultWeight(), style(sub, 12.5f), maxLines = 2)
                Spacer(GlanceModifier.width(10.dp)); Go("원두 보기", open(Go.BEANS))
            }
            return@Column
        }
        val st = b.status(); val best = bestWay(b, recs)
        if (h >= 160.dp) Text(when (st) { St.READY -> "지금 마시기 좋은 원두"; St.RESTING -> "곧 마시기 좋은 원두"; else -> "먼저 비울 원두" }, style = style(sub, 12.5f), maxLines = 1)
        Text(b.label, style = style(txt, 19f, FontWeight.Bold), maxLines = 1)
        if (h >= 130.dp) Row(GlanceModifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.background(ImageProvider(if (st == St.READY) R.drawable.w_pill_green else R.drawable.w_pill)).padding(horizontal = 9.dp, vertical = 2.dp)) {
                Text(when (st) { St.READY -> "마시기 좋음"; St.RESTING -> "디개싱 중"; else -> "좋은 때 지남" }, style = style(if (st == St.READY) green else sub, 12f, FontWeight.Medium), maxLines = 1)
            }
            Text((if (b.roast == null) "" else if (st == St.RESTING) "${b.rest - b.age()}일 뒤 · " else "${b.age()}일째 · ") + "${b.left.n()}g 남음", GlanceModifier.padding(start = 8.dp), style(sub, 12.5f), maxLines = 1)
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Text(if (best == null) (if (slim) "아직 안 내렸어요" else "이 원두로 아직 안 내렸어요") else if (best.rating > 0) (if (slim) "가장 맛있던 방법" else "이 원두로 가장 맛있던 방법") else if (slim) "지난번 방법" else "이 원두로 지난번에 내린 방법", style = style(sub, 12f), maxLines = 1)
                Text(best?.let { r -> listOfNotNull(r.name, r.dose?.let { "${it.n()}g" }, r.tempC?.takeIf { !slim }?.let { "${it.n()}℃" }).joinToString(" · ") } ?: "레시피를 골라 보세요", style = style(txt, 14.5f, FontWeight.Medium), maxLines = 1)
            }
            Spacer(GlanceModifier.width(10.dp))
            if (best == null) Go("고르기", open(Go.RECIPES)) else Go("내리기", open(Go.BREW, best.id))
        }
    }
}

@Composable
private fun Go(label: String, tap: Action) = Box(GlanceModifier.height(44.dp).background(ImageProvider(R.drawable.w_btn)).clickable(tap).padding(horizontal = 18.dp), Alignment.Center) {
    Text(label, style = style(ink, 14f, FontWeight.Bold), maxLines = 1)
}
