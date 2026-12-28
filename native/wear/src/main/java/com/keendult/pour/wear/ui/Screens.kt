package com.keendult.pour.wear.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.n
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.ui.bloom
import com.keendult.pour.test.ui.bloomHeight
import com.keendult.pour.test.ui.bloomWidth
import com.keendult.pour.wear.At
import com.keendult.pour.wear.WatchModel
import com.keendult.pour.wear.demo
import java.util.Calendar
import kotlin.math.floor
import kotlin.math.max

/** [ask] = 권한을 물어보고 되면 그다음 일을 함 */
@Composable
fun WatchApp(vm: WatchModel, ask: (phone: Boolean, then: () -> Unit) -> Unit) = Box(Modifier.fillMaxSize().background(Color.Black)) { Screen(vm.at, vm, ask) }

@Composable
fun Screen(a: At, vm: WatchModel, ask: (Boolean, () -> Unit) -> Unit) = when (a) {
    At.Home -> Home(vm, ask)
    is At.Find -> Find(a.list, vm)
    At.Modes -> Modes(vm)
    At.Free -> Free(vm)
    At.Groups -> Groups(vm)
    is At.Group -> Group(a.name, vm)
    is At.Info -> vm.recipe(a.id)?.let { Info(it, vm) } ?: Unit
    At.Brewing -> Brewing(vm)
    is At.Result -> Result(a.id, vm)
    At.History -> History(vm)
    At.Phone -> Phone(vm)
}

/** 겹친 BLOOM. 가운데 [cy], 너비 [w] (300칸) */
private fun DrawScope.logo(k: Float, cy: Float, w: Float, t: Float = 9f, bg: Color = Disc) { val z = w * k / bloomWidth("BLOOM"); bloom("BLOOM", 150 * k - w * k / 2, cy * k - bloomHeight("BLOOM") * z / 2, z, Txt, Acc, bg, t) }

/** 앱을 열면 로고가 튀어나온 채로 첫 화면이 됨 */
@Composable
private fun Home(vm: WatchModel, ask: (Boolean, () -> Unit) -> Unit) {
    val all by vm.records.list.collectAsStateWithLifecycle(); val t = remember { androidx.compose.animation.core.Animatable(if (opened) 9f else 0f) }
    LaunchedEffect(Unit) { if (!opened) { opened = true; t.animateTo(1.4f, tween(1400, easing = LinearEasing)); t.snapTo(9f) } }
    Dial("더블블룸", on = {
        Pill("저울에 연결", 58, 108, 184, 54, true) { ask(false) { vm.open(At.Find()) } }
        Pill("폰에 연결", 58, 170, 184, 54, false) { ask(true) { vm.open(At.Phone) } }
        Press({ vm.open(At.History) }, Modifier.place(90, 230, 120, 46), Color.Transparent) { Words(if (all.isEmpty()) "기록" else "기록 ${all.size}", sp(21).text(), Sub) }
    }) { disc(); it.logo(k, 68f, 104f, t.value) }
}
private var opened = false

/** 저절로 붙는 중 · 직접 고르기 */
@Composable
private fun Find(list: Boolean, vm: WatchModel) {
    val s by vm.scale.state.collectAsStateWithLifecycle(); Awake()
    if (!list) {
        val a by rememberInfiniteTransition(label = "find").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "find")
        val name = s.label
        Dial("저울 찾는 중", on = { Pill("직접 고르기", 68, 184, 164, 50, false) { vm.open(At.Find(true)) } }) {
            ring(a, true); disc(); text(150f, 104f, 28f, Txt, if (s.placeOff && name.isEmpty()) "위치를 켜 주세요" else if (name.isEmpty()) "저울 찾는 중" else name); text(150f, 146f, 21f, Sub, if (s.placeOff && name.isEmpty()) "워치 설정에 있어요" else if (name.isEmpty()) "저울을 켜 주세요" else "연결하는 중")
        }
    } else Rows {
        item { Head(if (s.placeOff) "위치를 켜 주세요" else if (s.found.isEmpty()) "저울 찾는 중" else "저울 고르기") }
        s.found.sortedByDescending { it.rssi }.forEach { f -> item { Row1(com.keendult.pour.test.scale.scaleShown(f.name), if (f.known) "전에 쓴 저울" else "", main = f.known) { vm.scale.connect(f.address, f.name) } } }
        item { Row1("체험 저울", "저울 없이 해 보기") { vm.scale.stopPicking(); vm.scale.startDemo() } }
    }
}

@Composable
private fun Modes(vm: WatchModel) {
    val s by vm.scale.state.collectAsStateWithLifecycle(); val on = s.link == com.keendult.pour.test.scale.Link.ON
    Rows {
        item { Head(if (on) s.label + (s.battery?.let { " $it%" } ?: "") else "저울을 다시 찾는 중") }
        item { Row1("바로 측정", main = true) { vm.open(At.Free) } }
        item { Row1("레시피로 내리기") { vm.open(At.Groups) } }
        item { Row1("자동 시작", if (vm.auto) "켜짐 · 부으면 바로 시작해요" else "꺼짐") { vm.flipAuto() } }
    }
}

@Composable
private fun Free(vm: WatchModel) {
    val u = vm.free; Awake()
    Dial("${u.weight.g()}그램, ${clock(u.time)}", on = {
        val clear = !u.running && u.time > 0
        Press({ vm.zero() }, Modifier.place(74, 194, 66, 66), Btn) { Words(if (clear) "처음" else "영점", sp(20).text()) }
        Press({ vm.startStop() }, Modifier.place(160, 194, 66, 66).say(if (u.running) "멈춤" else "시작"), Acc) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val z = size.width / 66; if (u.running) for (x in listOf(26f, 40f)) drawLine(OnAcc, Offset(x * z, 21 * z), Offset(x * z, 45 * z), 7 * z)
                else drawPath(Path().apply { moveTo(26 * z, 20 * z); lineTo(47 * z, 33 * z); lineTo(26 * z, 46 * z); close() }, OnAcc)
            }
        }
    }) {
        ring((u.time % 60 / 60).toFloat(), u.time > 0); disc()
        text(150f, 66f, 21f, if (u.on && u.live || !u.on && u.time == 0.0) Sub else Warn, if (!u.on) "저울을 다시 찾는 중" else if (!u.live) "신호 기다리는 중" else u.name)
        text(150f, 138f, 72f, Txt, if (!u.on) "-" else if (kotlin.math.abs(u.weight) >= 100) u.weight.toInt().toString() else u.weight.g(), small = "g" to 28f)
        text(142f, 178f, 29f, Txt, clock(u.time), side = 1); text(158f, 178f, 29f, Blue, max(0.0, u.flow).g(), side = 2, small = "g/s" to 17f, room = 110f)
    }
}

// ---------- 레시피 ----------
private const val MINE = "내 레시피"
/** 이름 끝의 "· 15g"은 아랫줄에 있으니 뺌 */
private fun Recipe.short() = name.removeSuffix(" · ${dose.n()}g")
private fun Recipe.brief() = "${dose.n()}g · ${pourWater.n()}g · ${pours.size}번"
@Composable
private fun Groups(vm: WatchModel) = Rows {
    val used = vm.recent.mapNotNull(vm::recipe)
    item { Head("레시피") }
    used.take(3).forEach { r -> item { Row1(r.short(), r.brief(), main = r === used[0]) { vm.open(At.Info(r.id)) } } }
    val mine = vm.book.own; if (mine.isNotEmpty()) item { Row1(MINE, "${mine.size}개") { vm.open(At.Group(MINE)) } }
    vm.book.grouped(vm.book.lib).forEach { l -> item { Row1(l[0].group, "${l.size}개") { vm.open(At.Group(l[0].group)) } } }
}
@Composable
private fun Group(name: String, vm: WatchModel) = Rows {
    item { Head(name) }
    (if (name == MINE) vm.book.own else vm.book.lib.filter { it.group == name }).forEach { r -> item { Row1(r.short(), r.brief()) { vm.open(At.Info(r.id)) } } }
}
@Composable
private fun Info(r: Recipe, vm: WatchModel) = Rows {
    item { Head(r.name, 3) }
    item { Row1("내리기", main = true) { vm.brew(r) } }
    item { Line("원두", "${r.dose.n()}g") }
    item { Line("물", "${r.pourWater.n()}g") }
    if (r.tempText.isNotEmpty()) item { Line("온도", r.tempText) }
    if (r.dripperText.isNotEmpty()) item { Line("드리퍼", r.dripperText) }
    r.pours.forEachIndexed { i, p -> item { Line(p.at?.let { clock(it) } ?: "${i + 1}번째", "${p.goal}까지") } }
    if (r.end.isNotEmpty()) item { Line("끝", r.end) }
}

@Composable
private fun Brewing(vm: WatchModel) {
    val u = vm.brewUi ?: return; Awake()
    val prep = u.phase == Phase.PREP; val still = prep || u.phase == Phase.READY
    Dial(listOf(u.look.top, u.look.big + u.look.unit, u.look.line).filter { it.isNotEmpty() }.joinToString(", "),
        Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, enabled = !still) { vm.buttons = !vm.buttons }, on = {
            if (still) Pill(if (prep && u.water) "준비 끝" else if (prep && u.dosed) "다 담았어요" else "영점", 80, 218, 140, 48, true) { if (prep && u.water) vm.prepared() else vm.zero() }
            if (vm.buttons && !still) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .96f), androidx.compose.foundation.shape.CircleShape)) {
                val by = u.phase == Phase.BYPASS
                if (!by) Pill(if (u.paused) "이어서" else "일시정지", 58, 62, 184, 54, true) { vm.pause() }
                Pill("여기서 끝내기", 58, 124, 184, 54, false) { vm.stop() }
                Pill("닫기", 98, 186, 104, 50, false) { vm.buttons = false }
            }
        }) { look(u.look) }
}

// ---------- 결과 · 기록 ----------
@Composable
private fun Result(id: String, vm: WatchModel) {
    val all by vm.records.list.collectAsStateWithLifecycle(); val r = all.find { it.id == id } ?: return
    var sure by remember { mutableStateOf(false) }
    BoxDial { side ->
        ScalingLazyColumn(Modifier.fillMaxSize(), rememberScalingLazyListState(0, 0), PaddingValues(horizontal = 0.dp, vertical = 0.dp), autoCentering = null, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Box(Modifier.size(side)) { ResultFace(r) } }
            items1(r)
            item { Row1(if (sure) "한 번 더 누르면 지워요" else "기록 지우기", pad = true) { if (sure) vm.delete(id) else sure = true } }
            item { Box(Modifier.heightIn(side * .22f)) }
        }
    }
}
private fun ScalingLazyListScope.items1(r: Record) {
    if (r.steps.isNotEmpty()) item { Head(r.name, 2, pad = true) }
    r.dose?.let { item { Line("원두", "${it.n()}g", true) } }
    r.steps.forEachIndexed { i, s -> item { Line("${i + 1}번째", s.endW?.let { w -> "${w.n()}g" + (s.off?.let { o -> if (kotlin.math.abs(o) < .5) "" else " (${if (o > 0) "+" else ""}${o.toInt()})" } ?: "") } ?: "-", true) } }
    if (r.seconds > 0) item { Line("평균", "%.1fg/s".format(java.util.Locale.US, r.poured / r.seconds), true) }
}
@Composable
private fun ResultFace(r: Record) = Dial("완성, ${clock(r.seconds)}, ${r.water.n()}그램") { d ->
    disc(); text(150f, 66f, 21f, Sub, if (r.demo) "체험" else "완성"); text(150f, 116f, 46f, Txt, clock(r.seconds))
    val l = r.samples; val top = max(1.0, l.maxOfOrNull { it.w } ?: 1.0); val end = max(1.0, r.seconds)
    if (l.size > 1) d.drawPath(Path().apply { var m = 0.0; l.forEachIndexed { i, s -> m = max(m, s.w); val x = (58 + 184 * (s.t / end).coerceIn(0.0, 1.0)).toFloat() * k; val y = (222 - 88 * m / top).toFloat() * k; if (i == 0) moveTo(x, y) else lineTo(x, y) } }, Blue, style = Stroke(5 * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    text(150f, 258f, 22f, Txt, "${r.water.n()}g" + (r.score?.let { " · ${it}점" } ?: ""))
}

@Composable
private fun History(vm: WatchModel) {
    val all by vm.records.list.collectAsStateWithLifecycle()
    if (all.isEmpty()) Dial("기록 없음") { disc(); text(150f, 146f, 26f, Txt, "아직 기록이 없어요"); text(150f, 180f, 20f, Sub, "저울에 연결해 내려 보세요") }
    else Rows { item { Head("기록") }; all.take(50).forEach { r -> item { Row1("${clock(r.seconds)} · ${r.water.n()}g", listOf(whenOf(r.date), if (r.steps.isEmpty()) "" else r.name).filter { it.isNotEmpty() }.joinToString(" · ")) { vm.open(At.Result(r.id)) } } } }
}
internal fun whenOf(t: Long, now: Long = System.currentTimeMillis()): String {
    val a = Calendar.getInstance().apply { timeInMillis = t }; val b = Calendar.getInstance().apply { timeInMillis = now }
    val days = floor(((b.timeInMillis + b[Calendar.ZONE_OFFSET] + b[Calendar.DST_OFFSET]) / 864e5)).toLong() - floor((a.timeInMillis + a[Calendar.ZONE_OFFSET] + a[Calendar.DST_OFFSET]) / 864e5).toLong()
    val h = "%d:%02d".format(a[Calendar.HOUR_OF_DAY], a[Calendar.MINUTE])
    return if (days == 0L) "오늘 $h" else if (days == 1L) "어제 $h" else "${a[Calendar.MONTH] + 1}월 ${a[Calendar.DAY_OF_MONTH]}일"
}

// ---------- 폰에 연결 ----------
@Composable
private fun Phone(vm: WatchModel) {
    val s by vm.phone.state.collectAsStateWithLifecycle(); val l = vm.phoneLook; Awake()
    LaunchedEffect(s.lost) { if (s.lost) vm.phoneLost() }; LaunchedEffect(s.connected) { if (s.connected) vm.phoneOn() }
    val a by rememberInfiniteTransition(label = "phone").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "phone")
    val e = s.error
    if (e != null && !s.connected) Dial(e) { disc(); text(150f, 146f, 24f, Warn, e.substringBefore(" · ")); text(150f, 180f, 20f, Sub, e.substringAfter(" · ", "")) }
    else if (s.lost) Dial("폰과 끊겼어요") { ring(l?.ring ?: 0f, false); disc(); text(150f, 112f, 25f, Warn, "폰과 끊겼어요"); text(150f, 176f, 54f, Txt, clock(s.told?.time ?: 0.0)); text(150f, 214f, 21f, Sub, "다시 연결하는 중") }
    else if (l != null && s.connected) Dial(listOf(l.top, l.big + l.unit, l.line).filter { it.isNotEmpty() }.joinToString(", "), on = { s.told?.act?.takeIf { it.isNotEmpty() && s.told?.phase == com.keendult.pour.wear.Told.PREP }?.let { Pill(it, 95, 226, 110, 46, true) { vm.phoneTap() } } }) { look(l) }
    else Dial(if (s.connected) "폰과 연결됨" else "폰 기다리는 중") {
        ring(if (s.connected) 1f else a, !s.connected); disc(); it.logo(k, 96f, 120f)
        text(150f, 168f, 25f, if (s.connected) Good else Txt, if (s.connected) "폰과 연결됐어요" else "폰 기다리는 중"); text(150f, 202f, 20f, Sub, if (s.connected) "폰에서 내리면 보여요" else "폰에서 워치를 찾아 주세요")
    }
}

// ---------- 목록 부품 ----------
@Composable
private fun BoxDial(f: @Composable (androidx.compose.ui.unit.Dp) -> Unit) = androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) { f(minOf(maxWidth, maxHeight)) }
@Composable
private fun Rows(f: ScalingLazyListScope.() -> Unit) = ScalingLazyColumn(Modifier.fillMaxSize(), rememberScalingLazyListState(1), PaddingValues(horizontal = side() * .09f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), content = f)
@Composable private fun side() = LocalConfiguration.current.let { minOf(it.screenWidthDp, it.screenHeightDp) }.dp
@Composable
private fun Head(s: String, lines: Int = 1, pad: Boolean = false) = Words(s, 15.sp, Sub, modifier = Modifier.fillMaxWidth().padding(horizontal = if (pad) side() * .16f else 14.dp, vertical = 4.dp), lines = lines)
@Composable
private fun Row1(a: String, b: String = "", main: Boolean = false, pad: Boolean = false, onClick: () -> Unit) =
    Press(onClick, Modifier.fillMaxWidth().padding(horizontal = if (pad) side() * .12f else 0.dp).heightIn(min = 52.dp), if (main) Acc else Btn, RoundedCornerShape(26.dp)) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column(Modifier, Arrangement.spacedBy(1.dp), Alignment.CenterHorizontally) {
                Words(a, 16.sp, if (main) OnAcc else Txt, lines = 2); if (b.isNotEmpty()) Words(b, 13.sp, if (main) OnAcc else Sub, 500, lines = 1)
            }
        }
    }
@Composable
private fun Line(a: String, b: String, pad: Boolean = false) = Row(Modifier.fillMaxWidth().padding(horizontal = if (pad) side() * .17f else 16.dp, vertical = 2.dp), Arrangement.spacedBy(10.dp)) {
    Words(a, 15.sp, Sub, 500); Words(b, 15.sp, Txt, 600, Modifier.weight(1f), 2, androidx.compose.ui.text.style.TextAlign.End)
}
private fun Modifier.say(s: String) = semantics { contentDescription = s }
/** 내리는 동안 화면이 꺼지지 않게 */
@Composable
private fun Awake() { val v = LocalView.current; DisposableEffect(v) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } } }
