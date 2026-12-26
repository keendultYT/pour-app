package com.keendult.pour.test.ui

import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.RecipeSheet
import com.keendult.pour.test.RecipeViewModel
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.n

private val TAGS = listOf("" to "전체", "nocomp" to "대회 빼고", "공식" to "공식", "공유" to "공유", "대회" to "대회", "mine" to "내 것")

/** 레시피북 제목 줄. 좁거나 글자를 크게 쓰면 개수부터 빼서 아이콘 자리를 지킴 */
@Composable
fun BookBar(at: Int, count: Int, onPick: (Int) -> Unit, end: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = { Spacer(Modifier.weight(1f)) }) {
    val k = androidx.compose.ui.platform.LocalDensity.current.fontScale
    androidx.compose.foundation.layout.BoxWithConstraints { val h = LocalHinge.current?.takeIf { it.book }; val x = LocalStageEdge.current.x.coerceAtLeast(0f)
        val w = (if (h != null) minOf(maxWidth, with(androidx.compose.ui.platform.LocalDensity.current) { (h.left - x).toDp() }) else maxWidth) / k; TopBar("레시피북", tabs = { SubTabs(listOf(0 to "레시피", 1 to if (count > 0 && w >= 400.dp) "기록 $count" else "기록", 2 to "커뮤니티"), at, onPick) }, endPad = 4.dp, end = end) }
}

@Composable
fun RecipeList(vm: RecipeViewModel, open: String?, count: Int = 0, onPart: (Int) -> Unit = {}, /** 이번 주 챌린지 레시피 이름과 남은 날 */ challenge: Pair<String, String>? = null, /** 처음 쓰는 사람: 쉬운 레시피를 맨 위에 */ first: Boolean = false, /** 맨 위 안내 카드 */ tip: (() -> Unit)? = null, /** 안내가 이 카드로 들어온 횟수 */ call: Int = 0, topAt: (androidx.compose.ui.geometry.Rect) -> Unit = {}, /** 내리기로 고른 원두의 로스터리 권장 레시피 */ roast: Pair<Recipe, () -> Unit>? = null, onOpen: (Recipe) -> Unit) = Column(Modifier.fillMaxSize().background(pour.bg)) {
    BookBar(0, count, { if (it != 0) onPart(it) }) {
        Spacer(Modifier.weight(1f))
        IconButton({ vm.sheet = RecipeSheet.Form(null, false) }) { Glyph(Ico.plus, "레시피 추가", tint = pour.t2) }
    }
    vm.search?.let { Field("", it, { v -> vm.search = v }, Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp), hint = "레시피 · 드리퍼 · 사람 이름 찾기") }
    val searching = !vm.search.isNullOrBlank()
    Row(Modifier.fillMaxWidth().slides().padding(horizontal = 16.dp).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
        IconChip(if (vm.search == null) Ico.search else Ico.close, if (vm.search == null) "찾기" else "찾기 닫기") { vm.search = if (vm.search == null) "" else null }
        if (searching) return@Row
        IconChip(Ico.shuffle, "오늘의 레시피 뽑기", vm::spin)
        PickChip("드리퍼", vm.drip, { vm.sheet = RecipeSheet.Drippers }) { vm.drip = null }
        PickChip("원두 g", vm.dose?.let { "원두 ${it.n()}g" }, { vm.sheet = RecipeSheet.Dose }) { vm.dose = null }
        if (vm.book.fav.isNotEmpty()) Chip("즐겨찾기 ${vm.book.shown.count { it.key in vm.book.fav }}", vm.favOnly, { vm.favOnly = !vm.favOnly })
        TAGS.forEach { (k, l) -> Chip(l, vm.tag == k, { vm.tag = k }) }
    }
    if (!vm.ready) return@Column
    val list = vm.listed()
    val groups = if (searching || vm.favOnly) listOf(list) else vm.book.grouped(list)
    HintList(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (list.isEmpty()) item { Text(if (searching) "찾는 레시피가 없어요" else "이 조건의 레시피가 없어요", Modifier.fillMaxWidth().padding(40.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
        val top = Modifier.onGloballyPositioned { topAt(it.boundsInWindow()) }; val plain = !searching && !vm.favOnly && vm.drip == null && vm.tag.isEmpty()
        if (tip != null && plain) item(key = "tip") { BookTip(Modifier.animateItem().then(top), tip) }
        if (roast != null && !searching) item(key = "roast") { RoastOffer(roast.first, Modifier.animateItem(), roast.second) }
        val easy = if (first && !searching && !vm.favOnly && vm.drip == null && vm.tag.isEmpty()) vm.book.all.find { it.name == EASY } else null
        if (easy != null) item(key = "first") { RecipeCard(easy, vm.dose, easy.key in vm.book.fav, easy.id == open, { vm.fav(easy) }, Modifier.animateItem().then(if (tip == null) top else Modifier).calls(call), first = true) { onOpen(easy) } }
        val hot = challenge?.takeIf { !searching && !vm.favOnly && vm.drip == null && vm.tag.isEmpty() }?.let { (n, d) -> vm.book.all.find { it.name == n }?.to(d) }
        if (hot != null) item(key = "challenge") { RecipeCard(hot.first, vm.dose, hot.first.key in vm.book.fav, hot.first.id == open, { vm.fav(hot.first) }, Modifier.animateItem(), hot.second) { onOpen(hot.first) } }
        groups.forEachIndexed { i, l ->
            if (i > 0) item { HorizontalDivider(Modifier.padding(vertical = 4.dp), color = pour.line) }
            items(l, key = { it.key }) { r -> RecipeCard(r, vm.dose, r.key in vm.book.fav, r.id == open, { vm.fav(r) }, Modifier.animateItem()) { onOpen(r) } }
        }
        if (!searching) item {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                if (vm.book.away.isNotEmpty()) LineButton("숨긴 레시피 ${vm.book.away.size}개", { vm.sheet = RecipeSheet.Hidden }, Modifier.weight(1f))
                if (vm.book.order.isNotEmpty()) LineButton("기본 순서로", { vm.resetOrder() }, Modifier.weight(1f))
            }
        }
    }
}

/** 거르기 줄 맨 앞의 둥근 단추 */
@Composable
private fun IconChip(v: androidx.compose.ui.graphics.vector.ImageVector, name: String, onClick: () -> Unit) = PressBox(onClick, shape = androidx.compose.foundation.shape.CircleShape, color = pour.card, contentColor = pour.t2, border = BorderStroke(1.dp, pour.line)) {
    Box(Modifier.size(38.dp), Alignment.Center) { Glyph(v, name, 20.dp) }
}

/** 고르기 전에는 '드리퍼 ▾', 고른 뒤에는 값과 ✕ */
@Composable
private fun PickChip(name: String, value: String?, onPick: () -> Unit, onClear: () -> Unit) = PressBox(
    { if (value == null) onPick() else onClear() }, shape = androidx.compose.foundation.shape.CircleShape, color = if (value != null) pour.acc.copy(alpha = .1f) else pour.card,
    contentColor = if (value != null) pour.acc else pour.t2, border = BorderStroke(if (value != null) 1.5.dp else 1.dp, if (value != null) pour.acc else pour.line),
) {
    Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(value ?: name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Glyph(if (value == null) Ico.down else Ico.close, if (value == null) null else "풀기", 16.dp)
    }
}

/** 처음 내리는 사람에게 권하는 것 */
private const val EASY = "랜스 더블블룸 · 15g"

@Composable
private fun RecipeCard(r0: Recipe, vd: Double?, fav: Boolean, on: Boolean, onFav: () -> Unit, modifier: Modifier = Modifier, /** 이번 주 챌린지면 남은 날 */ left: String? = null, first: Boolean = false, onClick: () -> Unit) {
    val r = if (vd != null && !r0.ratio) r0.of(vd) else r0
    PressBox(
        onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (on || left != null || first) 1.5.dp else 1.dp, if (on || left != null || first) pour.acc else pour.line),
    ) {
        Column(Modifier.padding(start = 14.dp, bottom = 12.dp)) {
            if (first) Text("처음이면 이것부터", Modifier.padding(top = 12.dp), color = pour.acc, style = MaterialTheme.typography.labelLarge)
            if (left != null) Row(Modifier.fillMaxWidth().padding(end = 14.dp, top = 12.dp), Arrangement.SpaceBetween) { Text("이번 주 챌린지", color = pour.acc, style = MaterialTheme.typography.labelLarge); Text(left, color = pour.acc, style = MaterialTheme.typography.labelLarge) }
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(top = 12.dp)) {
                    Text(r0.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(r0.by, r0.dripperText).filter { it.isNotEmpty() }.joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(if (r0.own) "내가 추가" else r0.tag, Modifier.padding(top = 15.dp, start = 8.dp), color = pour.sub, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                IconButton(onFav) { Glyph(if (fav) Ico.starOn else Ico.star, if (fav) "즐겨찾기 빼기" else "즐겨찾기에 넣기", 22.dp, if (fav) pour.acc else pour.sub) }
            }
            Numbers(r, Modifier.padding(top = 8.dp, end = 14.dp))
        }
    }
}

/** 원두 → 물 · 비율 · 온도 · 시간. 원래 양과 다르면 주황 */
@Composable
private fun Numbers(r: Recipe, modifier: Modifier = Modifier) {
    val st = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM)
    @Composable fun RowScope.cell(k: String, v: String, w: Float, hot: Boolean = false) = Column(Modifier.weight(w)) {
        Text(k, color = pour.sub, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(v, color = if (hot) pour.acc else pour.txt, style = st, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
    val t = r.tempText.split(Regex("\\s*[→(]")).first().trim().let { s -> Regex("^[\\d.~\\s]+[℃°]C?").find(s)?.value ?: s }
    // 글자를 크게 쓰는 폰에서는 두 줄로
    val big = LocalDensity.current.fontScale > 1.2f || LocalHinge.current?.book == true
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            cell("원두 → 물", "${r.dose.n()} → ${r.pourWater.n()}g", if (big) 1.45f else 1.3f, r.scaled)
            cell("비율", "1:${(r.pourWater / r.dose).g()}", if (big) 1f else .85f)
            if (!big) { if (t.isNotEmpty()) cell("온도", t, 1.12f); cell("시간", r.end.ifEmpty { "3분 안팎" }, 1.25f) }
        }
        if (big) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { cell("시간", r.end.ifEmpty { "3분 안팎" }, 1.45f); if (t.isNotEmpty()) cell("온도", t, 1f) }
    }
}

