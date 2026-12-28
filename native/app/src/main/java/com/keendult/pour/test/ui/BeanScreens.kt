package com.keendult.pour.test.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.BeanDraft
import com.keendult.pour.test.Picker
import com.keendult.pour.test.ShelfViewModel
import com.keendult.pour.test.data.Bean
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keendult.pour.test.data.CUP_G
import com.keendult.pour.test.data.won
import com.keendult.pour.test.data.LEVELS
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.Pack
import com.keendult.pour.test.data.St
import com.keendult.pour.test.data.lastTop
import com.keendult.pour.test.data.Water
import com.keendult.pour.test.data.byReady
import com.keendult.pour.test.data.hardFor
import com.keendult.pour.test.data.info
import com.keendult.pour.test.data.md
import com.keendult.pour.test.data.n
import com.keendult.pour.test.data.own
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.keendult.pour.test.data.r1
import com.keendult.pour.test.data.restOf
import com.keendult.pour.test.data.peakOf
import com.keendult.pour.test.data.today0
import com.keendult.pour.test.data.undated
import kotlin.math.max
import kotlin.math.min

// ---------- 카드 (원두 탭 · 고르기가 같이 씀) ----------
@Composable
fun Thumb(b: Bean, size: Dp = 52.dp) = if (!b.own) Face(b, size) else Box(Modifier.size(size)) { Face(b, size); Flame(Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp)) }

/** 직접 볶은 원두에 붙는 불꽃 */
@Composable
internal fun Flame(modifier: Modifier = Modifier) { val c = pour; Canvas(modifier.size(22.dp).semantics { contentDescription = "직접 볶음" }) {
    drawCircle(c.card); drawCircle(c.btn, size.minDimension / 2 - 2.dp.toPx())
    val k = size.minDimension / 30; scale(k, k, Offset.Zero) { drawPath(FLAME, c.btnInk) }
} }
private val FLAME = androidx.compose.ui.graphics.vector.PathParser().parsePathString("M15 7.5c4 4 6 6.5 6 9.5a6 6 0 0 1-12 0c0-2 1-3.5 2.5-4.5 .5 1.500 1.500 2 2 2 .5-2.500 .5-4.500 1.500-7z").toPath()

@Composable
private fun Face(b: Bean, size: Dp) {
    val pic = remember(b.photo) {
        b.photo?.substringAfter(",", "")?.takeIf { it.isNotEmpty() }?.let { try { Base64.decode(it, Base64.DEFAULT).let { a -> BitmapFactory.decodeByteArray(a, 0, a.size) }?.asImageBitmap() } catch (_: Exception) { null } }
    }
    val h = (b.name.ifEmpty { b.id }.sumOf { it.code } % 360).toFloat()
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color.hsl(h, .38f, .32f), Color.hsl((h + 30) % 360, .3f, .18f)))), Alignment.Center,
    ) {
        if (pic != null) Image(pic, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else com.keendult.pour.test.Capped { Text(b.origin.ifEmpty { b.name }.take(5).trim(), Modifier.padding(4.dp), color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2) }
    }
}

/** 디개싱 막대: 회색 디개싱 · 초록 마시기 좋음 · 흐린 초록 지남, 점은 오늘 */
@Composable
fun AgeBar(b: Bean, modifier: Modifier = Modifier) {
    val c = pour
    val off = b.status() == St.FROZEN || b.status() == St.DONE
    Canvas(modifier.height(8.dp)) {
        val h = 4.dp.toPx(); val y = (size.height - h) / 2; val r = CornerRadius(h / 2)
        if (off || b.roast == null) { drawRoundRect(if (off) c.water.copy(alpha = .35f) else c.line, Offset(0f, y), Size(size.width, h), r); return@Canvas }
        val pk = max(b.rest + 1, b.peak); val end = pk * 1.25f
        fun x(d: Int) = size.width * (d / end).coerceIn(0f, 1f)
        drawRoundRect(c.green.copy(alpha = .28f), Offset(0f, y), Size(size.width, h), r)
        drawRect(c.green, Offset(x(b.rest), y), Size(x(pk) - x(b.rest), h))
        drawRoundRect(c.sub.copy(alpha = .7f), Offset(0f, y), Size(x(b.rest), h), r)
        val p = x(b.age()).coerceIn(4.dp.toPx(), size.width - 4.dp.toPx())
        drawCircle(c.card, 5.dp.toPx(), Offset(p, size.height / 2)); drawCircle(c.txt, 3.5.dp.toPx(), Offset(p, size.height / 2))
    }
}

@Composable
fun BeanCard(b: Bean, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, pack: Int = 0, /** 지난번에 넣은 g */ dose: Double? = null) {
    val cups = b.cups(dose)
    val st = b.status(); val x = b.pack(pack); val ice = b.live("f").size; val room = b.live("r").size; val low = com.keendult.pour.test.tight() || LocalHinge.current?.book == true   // 글씨가 크고 폰이 좁으면 날짜와 양을 이름 아래로
    PressBox(
        onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt,
        border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
    ) {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Thumb(b)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(b.label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (b.own) Text("직접 볶음", color = pour.acc, style = MaterialTheme.typography.labelMedium)
                val sub = if (b.own) b.notes else b.sub
                if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (x == null && room > 0) Text("상온 소분 $room", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                if (x == null && ice > 0) Ice("얼린 소분 $ice")
                if (low) FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    if (x != null) Text("${packName(x)} ${b.live(x.k).size} · ${x.no}번부터", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                    else Text(b.days(), color = when { st == St.READY && b.roast != null -> pour.green; st == St.FROZEN -> pour.water; else -> pour.sub }, style = MaterialTheme.typography.bodySmall)
                    if (x == null && cups > 0) Text("약 ${cups}잔", style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM))
                    Text("${(x?.g ?: b.left).n()}g", color = if (x == null && cups > 0) pour.sub else pour.txt, style = (if (x == null && cups > 0) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmall).copy(fontFeatureSettings = TNUM))
                }
            }
            if (!low) Column(Modifier.width(86.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.35f)), Arrangement.spacedBy(4.dp), Alignment.End) {
                if (x != null) {
                    if (x.k == "f") Ice("얼린 소분 $ice") else Text("상온 소분 $room", color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    Text("${x.no}번부터" + (b.ageOf(x)?.let { " · ${it}일째" } ?: ""), color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    Text("${x.g.n()}g", style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM))
                } else {
                    Text(b.days(), color = when { st == St.READY && b.roast != null -> pour.green; st == St.FROZEN -> pour.water; else -> pour.sub }, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, maxLines = 2)
                    if (st != St.DONE) AgeBar(b, Modifier.fillMaxWidth())
                    if (cups > 0) Column(horizontalAlignment = Alignment.End) {
                        Text("약 ${cups}잔", style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)); Text("${b.left.n()}g", color = pour.sub, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM))
                    } else Text("${b.left.n()}g", style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM))
                }
            }
        }
    }
}

/** 상온 소분 · 얼린 소분 · 선물 소분 */
fun packName(x: Pack) = when (x.k) { "r" -> "상온 소분"; "g" -> "선물 소분"; else -> "얼린 소분" }

@Composable
fun Ice(s: String) = Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
    Glyph(Ico.snow, null, 14.dp, pour.water); Text(s, color = pour.water, style = MaterialTheme.typography.bodySmall, maxLines = 1)
}

// ---------- 목록 ----------
private const val NODATE = "NODATE"; private const val OWN = "OWN"
private fun inside(b: Bean, f: String?) = f == null || if (f == OWN) b.own else if (b.roast == null && b.status() == St.READY) f == NODATE || (f == "FROZEN" && b.live("f").isNotEmpty()) else b.status().let { if (it == St.OLD) St.READY else it }.name == f || (f == "FROZEN" && b.live("f").isNotEmpty())
/** 원두 목록에 보이는 순서 */
fun beanOrder(vm: ShelfViewModel, beans: List<Bean>): List<Bean> {
    val f = vm.filter?.takeIf { x -> beans.any { inside(it, x) } }; val q = vm.query.trim()
    val (gone, live) = beans.filter { inside(it, f) && it.hit(q) }.partition { it.status() == St.DONE }
    return (if (vm.byAdded) live.sortedByDescending { it.created } else live.byReady()) + gone.sortedByDescending { it.created }
}

@Composable
fun BeanList(vm: ShelfViewModel, beans: List<Bean>, selected: String?, day: com.keendult.pour.test.data.RoastDay? = null, onOpen: (String) -> Unit) {
    val caps = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(com.keendult.pour.test.OrderDesk.MOST)) { vm.order.open(it) }
    if (beans.isEmpty()) {
        Column(Modifier.fillMaxSize().scrolls().padding(28.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text("원두를 등록해 두면 디개싱 상태와 남은 양을 알려 주고, 추출할 때 넣은 만큼 저절로 빼요.\n지금 쓰던 Pour 원두는 저울 옆 기록의 백업에서 가져올 수 있어요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            MainButton("원두 등록", { vm.form() })
        }
        return
    }
    val names = listOf(null to "전체", OWN to "직접 볶음", "READY" to "마시기 좋음", "RESTING" to "디개싱 중", NODATE to "날짜 없음", "FROZEN" to "냉동", "DONE" to "다 마심")
        .map { (k, l) -> Triple(k, l, beans.count { inside(it, k) }) }.filter { it.first == null || it.third > 0 }
    val f = vm.filter.takeIf { x -> names.any { it.first == x } }
    val q = vm.query.trim(); val list = beanOrder(vm, beans)
    val sum = beans.sumOf { max(0.0, it.left) }; val doses by vm.doses.collectAsStateWithLifecycle()
    HintList(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("acts") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("원두 등록", { vm.form() }, Modifier.weight(1f)); LineButton("캡처로 등록", { caps.open(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) { vm.say(NO_ALBUM) } }, Modifier.weight(1f))
            }
        }
        if (day?.soon == true) item("day") { RoastDayCard(day, { vm.green.day = true }, Modifier.animateItem()) }
        item("query") { Field("", vm.query, { vm.query = it }, Modifier.fillMaxWidth(), hint = "이름, 로스터리 찾기") }
        item("filter") { ChipRow(names.map { it.first to "${it.second} ${it.third}" }, f, { vm.filter = it }) }
        item("sum") {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("남은 원두 ${sum.n()}g · 약 ${beans.sumOf { it.cups(doses[it.id]) }}잔", Modifier.weight(1f), color = pour.t2, style = MaterialTheme.typography.bodySmall)
                TextButton({ vm.sortBy(!vm.byAdded) }) { Text(if (vm.byAdded) "등록 순" else "디개싱 순", color = pour.t2, style = MaterialTheme.typography.labelLarge) }
            }
        }
        val lack = beans.undated().size
        if (lack > 0) item("dates") { WayIn(Ico.cal, "로스팅 날짜 적기", if (lack > 1) "날짜 없는 원두 ${lack}개 · 한꺼번에 적을 수 있어요" else "날짜 없는 원두가 있어요", { vm.order.ask = com.keendult.pour.test.OrderAsk.Dates(null) }) }
        items(list, key = { it.id }) { b -> BeanCard(b, b.id == selected, { onOpen(b.id) }, Modifier.animateItem(), dose = doses[b.id]) }
        if (list.isEmpty()) item("none") { Text(if (q.isEmpty()) "이 상태의 원두가 없어요" else "찾는 원두가 없어요", Modifier.fillMaxWidth().padding(24.dp), color = pour.sub, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) }
    }
}

// ---------- 상세 ----------
private enum class Edit { LEFT, PRICE, REST, PEAK, TOP, DELETE }

@Composable
fun BeanDetail(vm: ShelfViewModel, b: Bean?, brews: List<Record>, showBack: Boolean, onBack: () -> Unit, /** 로스터리 권장 레시피로 내리기 */ onRoast: (Bean) -> Unit = {}, /** 직접 볶은 원두면 생두와 로스팅으로 가는 줄 */ from: (@Composable () -> Unit)? = null, /** 내린 맛이 다음 로스팅에 말해 주는 것 */ next: (@Composable () -> Unit)? = null, onRecord: (String) -> Unit) {
    if (b == null) { Empty("지운 원두예요"); return }
    var edit by rememberSaveable(b.id) { mutableStateOf<Edit?>(null) }
    val st = b.status(); val age = b.age(); val doses by vm.doses.collectAsStateWithLifecycle(); val dose = doses[b.id]; val one = dose ?: CUP_G.toDouble()
    fun save(f: (Bean) -> Bean) = vm.shelf.edit(b.id, f)
    Column(Modifier.fillMaxSize().background(pour.bg).scrolls().padding(start = EDGE, end = EDGE, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        StageHead(b.label, listOf(b.roaster, b.roast?.let { "${md(it)} 로스팅" }.orEmpty(), b.levelName).filter { it.isNotEmpty() }.joinToString(" · "), onBack.takeIf { showBack }, true, 2) { Thumb(b, 48.dp) }
        from?.invoke()
        if (b.card != null) RoastSection(vm, b, onRoast)
        val state = when (st) {
            St.DONE -> "다 마심"; St.FROZEN -> if (b.left <= 0) "얼린 소분만 있어요" else (if (b.roast == null) "냉동 중" else "냉동 중 · ${age}일째에서 멈춤")
            St.RESTING -> "디개싱 중 · ${b.rest - age}일 뒤"; St.READY -> if (b.roast == null) "로스팅 날짜가 없어요" else "마시기 좋음 · ${age}일째"; St.OLD -> "향이 줄어드는 중 · ${age}일째"
        }
        Section("디개싱 · 마시기 좋은 기간", state) {
            AgeBar(b, Modifier.fillMaxWidth())
            if (b.roast == null) {
                Text("로스팅 날짜를 적으면 언제부터 마시기 좋은지 알려 줘요.", Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                LineButton("로스팅 날짜 적기", { vm.order.ask = com.keendult.pour.test.OrderAsk.Dates(b.id) }, Modifier.fillMaxWidth().padding(top = 12.dp))
            } else Text("${b.rest}일에 디개싱이 끝나고 ${b.peak}일까지 마시기 좋아요." + if (b.level == "약") " 약배전은 보통 3~4주차에 맛이 가장 좋아요." else "", Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                if (b.roast != null) { LineButton("디개싱 ${b.rest}일", { edit = Edit.REST }, Modifier.weight(1f)); LineButton("${b.peak}일까지", { edit = Edit.PEAK }, Modifier.weight(1f)) }
                LineButton(if (b.frozenAt != null) "꺼내기" else "냉동", { save { it.freeze(it.frozenAt == null) }; vm.say(if (b.frozenAt != null) "꺼냈어요 · 날짜를 다시 세요" else "냉동해 두는 동안 날짜 세기를 멈춰요") }, Modifier.weight(1f))
            }
        }
        next?.invoke()
        if (b.roast != null || b.top != null) {
            val all by vm.shelf.beans.collectAsStateWithLifecycle(); val before = lastTop(all, b.name, b.roaster, b.id)
            Section("고점", b.top?.let { "로스팅 ${it}일째" }.orEmpty()) {
                Text(if (b.top != null) "같은 원두를 다시 등록하면 알려 줘요." else if (before != null) "지난번 고점은 로스팅 ${before}일째였어요." else "가장 맛있었던 날을 적어 두면, 같은 원두를 다시 살 때 알려 줘요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                LineButton(if (b.top != null) "고치기" else "고점 적기", { edit = Edit.TOP }, Modifier.fillMaxWidth().padding(top = 10.dp))
            }
        }
        Section("남은 양", "추출하면 넣은 만큼 빠져요") {
            val c = pour
            Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                drawRoundRect(c.well, cornerRadius = CornerRadius(size.height / 2))
                if (b.total > 0) drawRoundRect(c.t2, size = Size(size.width * (b.left / b.total).coerceIn(0.0, 1.0).toFloat(), size.height), cornerRadius = CornerRadius(size.height / 2))
            }
            val cups = b.cups(dose); val big = MaterialTheme.typography.titleMedium.toSpanStyle().copy(color = pour.txt)
            Text(buildAnnotatedString {
                if (cups > 0) { withStyle(big) { append("약 ${cups}잔") }; append(if (dose != null) " · 지난번처럼 ${one.n()}g씩" else " · 한 잔 ${one.n()}g으로 계산") }
                else append(if (b.left > 0) "한 잔(${one.n()}g)보다 적게 남았어요" else if (b.live().isNotEmpty()) "남은 원두는 모두 소분해 뒀어요" else "${b.total.n()}g을 다 마셨어요")
            }, Modifier.padding(vertical = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Stepper("${b.left.n()}g", "남은 양", { save { it.copy(left = max(0.0, r1(it.left - 1))) } }, { save { it.copy(left = r1(it.left + 1)).let { x -> if (x.left > x.total) x.copy(total = x.left) else x } } }, Modifier.weight(1.6f)) { edit = Edit.LEFT }
                LineButton(if (b.left > 0) "다 마심" else "다시 채우기", { save { it.copy(left = if (it.left > 0) 0.0 else it.total) } }, Modifier.weight(1f))
            }
        }
        val per = b.perG
        if (!b.own || per != null) Section("가격", b.price?.let { "${won(it.toDouble())} · ${(if (b.priceG > 0) b.priceG else b.total).n()}g" }.orEmpty()) {
            if (per == null) {
                Text("산 가격을 적으면 한 잔에 얼마인지 알려 줘요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
                LineButton("가격 적기", { edit = Edit.PRICE }, Modifier.fillMaxWidth().padding(top = 10.dp))
            } else FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Arrangement.spacedBy(8.dp)) {
                listOf("한 잔 (${one.n()}g)" to per * one, "1g" to per, "지금까지 마신 원두" to per * b.drunk).forEach { (k, v) -> Column(Modifier.weight(1f)) {
                    Text(k, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false); Text(won(v), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
                } }
            }
        }
        if (b.card == null && !b.own) RoastSection(vm, b, onRoast)
        val kinds = com.keendult.pour.test.data.PLACES.map { (k, n) -> Triple(k, n, b.live(k).size) }.filter { it.third > 0 }
        Section("소분한 것", kinds.joinToString(" · ") { "${it.second} ${it.third}" }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.firstOrNull()?.let { k -> LineButton("소분 보기", { vm.goTo = com.keendult.pour.test.PackKey(b.id, k.first) }, Modifier.weight(1f)) }
                if (b.left > 0) LineButton("소분하기", { vm.startPortion(b.id) }, Modifier.weight(1f))
                else if (kinds.isEmpty()) Text("남은 원두가 없어요", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Section("이 원두로 한 추출", "${brews.size}번") {
            if (brews.isEmpty()) Text("저울로 내리고 저장할 때 이 원두를 고르면 여기에 쌓여요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            brews.take(8).forEach { r ->
                PressBox({ onRecord(r.id) }, color = Color.Transparent, contentColor = pour.txt) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text(md(r.date), Modifier.width(44.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(amount(r) + if (r.rating > 0) " · 평가 ${r.rating}/5" else "", color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Glyph(Ico.next, null, 18.dp, pour.sub)
                    }
                }
            }
        }
        val kv = listOf("원산지" to b.origin, "지역" to b.region, "품종" to b.variety, "가공" to b.process, "로스터리" to b.roaster, "로스터리 노트" to b.notes).filter { it.second.isNotEmpty() }
        if (kv.isNotEmpty()) Facts(kv)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton("수정", { vm.form(b.id) }, Modifier.weight(1f)); LineButton("지우기", { edit = Edit.DELETE }, Modifier.weight(1f), pour.red)
        }
    }
    val close = { edit = null }
    when (edit) {
        Edit.LEFT -> NumberDialog("남은 양", b.left.n(), "g", onClose = close, onDone = { v -> if (v != null) save { it.copy(left = r1(v), total = max(it.total, r1(v))) } })
        Edit.PRICE -> NumberDialog("산 가격", b.price?.toString().orEmpty(), "원", "${b.total.n()}g을 산 가격이에요. 고치는 건 아래 '수정'에서 해요.", onClose = close, onDone = { v -> v?.toInt()?.takeIf { it > 0 }?.let { n -> save { it.copy(price = n, priceG = it.total) } } })
        Edit.REST -> NumberDialog("디개싱 일수", b.rest.toString(), "일", "비우면 ${b.levelName} 기본 ${restOf(b.level)}일이에요.", onClose = close, onDone = { v ->
            val n = v?.toInt(); if (n == null || n == restOf(b.level)) save { it.copy(restSet = null) } else if (n in 1 until b.peak) save { it.copy(restSet = n) } else vm.say("마시기 좋은 기간보다 작은 숫자로 적어 주세요")
        })
        Edit.PEAK -> NumberDialog("로스팅 며칠까지 마시기 좋은가요?", b.peak.toString(), "일", "비우면 ${b.levelName} 기본 ${peakOf(b.level)}일이에요.", onClose = close, onDone = { v ->
            val n = v?.toInt(); if (n == null || n == peakOf(b.level)) save { it.copy(peakSet = null) } else if (n in b.rest + 1..365) save { it.copy(peakSet = n) } else vm.say("디개싱 일수보다 큰 숫자로 적어 주세요")
        })
        Edit.TOP -> NumberDialog("고점은 로스팅 며칠째였나요?", (b.top ?: b.age().takeIf { it > 0 })?.toString().orEmpty(), "일", "비우면 지워요.", onClose = close, onDone = { v -> val n = v?.toInt(); if (n == null) save { it.copy(top = null) } else if (n in 1..365) save { it.copy(top = n) } else vm.say("1~365 사이로 적어 주세요") })
        Edit.DELETE -> AskDialog("이 원두를 지울까요?", "추출 기록은 남아요." + if (b.live().isNotEmpty()) " 소분한 것 ${b.live().size}개도 함께 지워져요." else "", "지우기", { onBack(); vm.removeBean(b.id) }, close)
        null -> {}
    }
}

// ---------- 등록·수정 ----------
@Composable
fun BeanFormPanel(vm: ShelfViewModel, d: BeanDraft) {
    var date by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(d.old != null) }
    val album = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { u -> vm.photo(d, u) } }
    val shot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) vm.photo(d, vm.shotUri()) }
    PanelTitle(if (d.old == null) "원두 등록" else "원두 수정")
    if (d.old == null) {
        val caps = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(com.keendult.pour.test.OrderDesk.MOST)) { vm.order.open(it) }
        WayIn(Ico.receipt, "구매내역 캡처로 등록", "네이버 결제내역 캡처면 돼요. 여러 장도 한 번에", { caps.open(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) { vm.say(NO_ALBUM) } }, Modifier.padding(top = 12.dp)); Label("직접 등록")
    }
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (d.photo != null) Thumb(Bean("x", d.name, photo = d.photo), 48.dp)
        LineButton("봉투 찍기", { try { shot.launch(vm.shotUri()) } catch (_: Exception) { vm.say("카메라 앱을 열지 못했어요") } }, Modifier.weight(1f))
        LineButton("앨범", { album.open(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) { vm.say(NO_ALBUM) } }, Modifier.weight(1f))
        if (d.photo != null) LineButton("빼기", { d.photo = null })
    }
    if (d.old == null) {
        Field("상품명 붙여 넣기", d.title, { d.fill(it) }, Modifier.padding(top = 14.dp), "원산지, 품종, 가공, 무게를 알아서 채워요", max = 160)
        val got = listOf("로스터리" to d.roaster, "원산지" to d.origin, "지역" to d.region, "품종" to d.variety, "가공" to d.process).filter { it.second.isNotEmpty() }
        if (d.title.isNotBlank() && got.isNotEmpty()) Text(got.joinToString(" · ") { "${it.first} ${it.second}" }, Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    }
    val all by vm.shelf.beans.collectAsStateWithLifecycle()
    if (d.old == null) lastTop(all, d.name, d.roaster)?.let { Note("전에 산 같은 원두는 로스팅 ${it}일째가 고점이었어요.") }
    Label("로스팅 날짜")
    val r = d.roast
    PickRow(if (r == null) "날짜 고르기" else fullDay(r), if (r == null) "" else ((today0() - r) / 86_400_000L).let { if (it <= 0) "오늘" else "${it}일 전" }, r == null, { date = true })
    Label("로스팅 정도"); Chips(LEVELS, d.level, { d.level = it })
    Label("양"); Options(listOf("100" to "100g", "200" to "200g", "250" to "250g", "500" to "500g"), d.total, { d.total = it })
    Field("", d.total, { d.total = it }, Modifier.padding(top = 8.dp), "직접 적기", "g", true)
    Field("가격 (안 적어도 돼요)", d.price, { d.price = it.filter(Char::isDigit) }, Modifier.padding(top = 16.dp), "예: 22000", "원", true)
    val pay = d.won; val gr = d.grams
    Text(if (pay != null && gr != null) "${won(pay.toDouble())} · 한 잔(${CUP_G}g)에 ${won(pay / gr * CUP_G)} · 1g에 ${won(pay / gr)}" else "적으면 한 잔에 얼마인지 알려 줘요.", Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    Label("보관"); Options(listOf(false to "상온", true to "냉동"), d.frozen, { d.frozen = it })
    if (d.frozen) Text("냉동하면 날짜 세기를 멈춰요.", Modifier.padding(top = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    Unfold(more, head = { if (!more) LineButton("이름 · 로스터리 · 노트 적기", { more = true }, Modifier.fillMaxWidth().padding(top = 16.dp)) }) { Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
        Field("이름", d.name, { d.name = it }, hint = "비워 두면 날짜로 지어요", max = 120)
        Field("로스터리", d.roaster, { d.roaster = it })
        val seen = all.map { it.roaster }.filter { it.isNotEmpty() && it != d.roaster && it.contains(d.roaster.trim(), true) }.distinct().take(5)
        if (seen.isNotEmpty()) Chips(seen.map { it to it }, null, { d.roaster = it })
        Field("로스터리 노트", d.notes, { d.notes = it }, hint = "예: 자스민, 복숭아, 홍차")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("원산지", d.origin, { d.origin = it }, Modifier.weight(1f)); Field("지역", d.region, { d.region = it }, Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("품종", d.variety, { d.variety = it }, Modifier.weight(1f)); Field("가공", d.process, { d.process = it }, Modifier.weight(1f)) }
        Field("로스터리 권장 디개싱", d.rest, { d.rest = it }, hint = "비우면 ${restOf(d.level)}일", unit = "일", number = true)
    } }
    Label("로스터리 권장 레시피 (안 넣어도 돼요)"); RoastSlot(vm.cards, vm.cardOf(d), d.card == null, { d.cardOff = true; d.card = it }, vm::say)
    val miss = d.missing
    if (miss != null) Note(miss)
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
        LineButton("취소", { vm.sheet = null }, Modifier.weight(1f)); MainButton(if (d.old == null) "등록" else "저장", { vm.saveBean(d) }, Modifier.weight(1.6f), miss == null)
    }
    if (date) DateDialog(d.roast, { d.roast = it }) { date = false }
}

fun fullDay(t: Long): String = java.text.SimpleDateFormat("yyyy년 M월 d일", java.util.Locale.KOREAN).format(java.util.Date(t))

// ---------- 고르기 ----------
@Composable
fun BeanPickPanel(vm: ShelfViewModel, p: Picker, beans: List<Bean>, onScan: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    fun pick(id: String?, no: Int = 0) { vm.picker = null; p.onPick(id, no) }
    val live = beans.filter { it.left > 0 }.byReady(); val kept = if (p.packs) listOf("r", "f").flatMap { k -> beans.byReady().mapNotNull { b -> b.live(k).firstOrNull()?.let { b to it } } } else emptyList()
    PanelTitle(p.title); val doses by vm.doses.collectAsStateWithLifecycle()
    if (kept.isNotEmpty()) LineButton("소분 QR 촬영", onScan, Modifier.fillMaxWidth().padding(top = 12.dp))
    if (live.size + kept.size > 4) Field("", q, { q = it }, Modifier.padding(top = 12.dp), "이름, 로스터리 찾기")
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        live.filter { it.hit(q.trim()) }.forEach { b -> BeanCard(b, p.current == b.id, { pick(b.id) }, dose = doses[b.id]) }
        kept.filter { it.first.hit(q.trim()) }.forEach { (b, x) -> BeanCard(b, p.current == "${b.id}#${x.no}", { pick(b.id, x.no) }, pack = x.no) }
        if (live.isEmpty() && kept.isEmpty()) Text("등록한 원두가 없어요. 원두/도감 탭에서 먼저 등록해 주세요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
    }
    if (p.none != null) LineButton(p.none, { pick(null) }, Modifier.fillMaxWidth().padding(top = 12.dp))
}

@Composable
fun WaterPickPanel(vm: ShelfViewModel, p: Picker, waters: List<Water>) {
    fun pick(id: String?) { vm.picker = null; p.onPick(id, 0) }
    PanelTitle(p.title)
    vm.shelf.bean(p.forBean)?.let { Note("이 원두에는 경도 ${hardFor(it).text()} 쪽을 권해요. 출발점이니 취향에 따라 바꿔요.") }
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        waters.forEach { w -> val i = w.info(waters)
            PressBox({ pick(w.id) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (w.id == p.current) 1.5.dp else 1.dp, if (w.id == p.current) pour.acc else pour.line)) {
                Column(Modifier.padding(14.dp)) {
                    Text(w.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(i.hardText + (i.filterOf?.filterDay()?.let { " · 필터 ${it}일째" } ?: ""), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (waters.isEmpty()) Text("저장한 물이 없어요. 원두/도감 탭의 물에서 생수나 조합을 저장해 주세요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium)
    }
    if (p.none != null) LineButton(p.none, { pick(null) }, Modifier.fillMaxWidth().padding(top = 12.dp))
}
