package com.keendult.pour.test.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

@Composable
fun RecipeList(vm: RecipeViewModel, open: String?, onOpen: (Recipe) -> Unit) = Column(Modifier.fillMaxSize().background(pour.bg)) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("레시피북", Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        IconButton(vm::spin) { Glyph(Ico.shuffle, "오늘의 레시피 뽑기", tint = pour.t2) }
        IconButton({ vm.search = if (vm.search == null) "" else null }) { Glyph(if (vm.search == null) Ico.search else Ico.close, if (vm.search == null) "찾기" else "찾기 닫기", tint = pour.t2) }
        IconButton({ vm.sheet = RecipeSheet.Form(null, false) }) { Glyph(Ico.plus, "레시피 추가", tint = pour.t2) }
    }
    vm.search?.let { Field("", it, { v -> vm.search = v }, Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp), hint = "레시피 · 드리퍼 · 사람 이름 찾기") }
    val searching = !vm.search.isNullOrBlank()
    if (!searching) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
        PickChip("드리퍼", vm.drip, { vm.sheet = RecipeSheet.Drippers }) { vm.drip = null }
        PickChip("원두 g", vm.dose?.let { "원두 ${it.n()}g" }, { vm.sheet = RecipeSheet.Dose }) { vm.dose = null }
        if (vm.book.fav.isNotEmpty()) Chip("즐겨찾기 ${vm.book.shown.count { it.key in vm.book.fav }}", vm.favOnly, { vm.favOnly = !vm.favOnly })
        TAGS.forEach { (k, l) -> Chip(l, vm.tag == k, { vm.tag = k }) }
    }
    if (!vm.ready) return@Column
    val list = vm.listed()
    val groups = if (searching || vm.favOnly) listOf(list) else vm.book.grouped(list)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (list.isEmpty()) item { Text(if (searching) "찾는 레시피가 없어요" else "이 조건의 레시피가 없어요", Modifier.fillMaxWidth().padding(40.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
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

/** 고르기 전에는 '드리퍼 ▾', 고른 뒤에는 값과 ✕ */
@Composable
private fun PickChip(name: String, value: String?, onPick: () -> Unit, onClear: () -> Unit) = Surface(
    { if (value == null) onPick() else onClear() }, shape = androidx.compose.foundation.shape.CircleShape, color = if (value != null) pour.acc.copy(alpha = .1f) else pour.card,
    contentColor = if (value != null) pour.acc else pour.t2, border = BorderStroke(if (value != null) 1.5.dp else 1.dp, if (value != null) pour.acc else pour.line),
) {
    Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(value ?: name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Glyph(if (value == null) Ico.down else Ico.close, if (value == null) null else "풀기", 16.dp)
    }
}

@Composable
private fun RecipeCard(r0: Recipe, vd: Double?, fav: Boolean, on: Boolean, onFav: () -> Unit, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val r = if (vd != null && !r0.ratio) r0.of(vd) else r0
    Surface(
        onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
    ) {
        Column(Modifier.padding(start = 14.dp, bottom = 12.dp)) {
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
    val big = LocalDensity.current.fontScale > 1.2f
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            cell("원두 → 물", "${r.dose.n()} → ${r.pourWater.n()}g", if (big) 1.45f else 1.3f, r.scaled)
            cell("비율", "1:${(r.pourWater / r.dose).g()}", if (big) 1f else .85f)
            if (!big) { if (t.isNotEmpty()) cell("온도", t, 1.12f); cell("시간", r.end.ifEmpty { "3분 안팎" }, 1.25f) }
        }
        if (big) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { cell("시간", r.end.ifEmpty { "3분 안팎" }, 1.45f); if (t.isNotEmpty()) cell("온도", t, 1f) }
    }
}

@Composable
fun RecipeDetail(vm: RecipeViewModel, r0: Recipe?, records: List<Record>, showBack: Boolean, onBack: () -> Unit, onBrew: (Recipe) -> Unit) {
    if (r0 == null) { Empty(if (vm.ready) "지운 레시피예요" else ""); return }
    var dose by rememberSaveable(r0.id, r0.dose) { mutableStateOf(if (r0.ratio) r0.dose else vm.dose ?: r0.dose) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var ask by rememberSaveable { mutableStateOf(false) }
    val r = if (r0.ratio) vm.book.ratio.recipe(dose) else r0.of(dose)
    val fav = r0.key in vm.book.fav
    fun set(v: Double) { dose = v.coerceIn(5.0, 60.0) }
    Column(Modifier.fillMaxSize().background(pour.bg)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showBack) IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = pour.txt, style = MaterialTheme.typography.titleLarge)
                    Text(listOf(r.by, r.dripperText).filter { it.isNotEmpty() }.joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                }
                IconButton({ vm.fav(r0) }) { Glyph(if (fav) Ico.starOn else Ico.star, if (fav) "즐겨찾기 빼기" else "즐겨찾기에 넣기", tint = if (fav) pour.acc else pour.sub) }
            }
            Section("내 원두 양", if (r.scaled && !r0.ratio) "원래 ${r0.dose.n()}g" else "") {
                Stepper("${r.dose.n()}g", "원두", { set(kotlin.math.ceil(dose) - 1) }, { set(kotlin.math.floor(dose) + 1) }, Modifier.fillMaxWidth()) { typing = true }
                Numbers(r, Modifier.padding(top = 12.dp))
                if (r.ice > 0) Note("얼음 ${r.ice.n()}g")
                if (r.scaled && !r0.ratio) Note("비율은 그대로예요. 아래 설명 글 속의 g은 원래 양(${r0.dose.n()}g) 기준이에요.")
            }
            if (r0.ratio) LineButton("배수와 시간 고치기", { vm.sheet = RecipeSheet.Ratio }, Modifier.fillMaxWidth())
            val mine = records.filter { it.name == r.name && it.seconds > 0 }
            if (mine.isNotEmpty()) Section("내 기록 ${mine.size}번", "평균 ${clock(mine.map { it.seconds }.average())}") {
                val sc = mine.mapNotNull { it.score }
                Text(if (sc.isEmpty()) "점수가 있는 기록은 아직 없어요" else "최고 ${sc.max()}점 · 최근 ${sc.take(5).reversed().joinToString(" → ")}", color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            }
            Section("준비", r.tempText) {
                Body(r.prep)
                if (r.water == null) Body(Recipe.RINSE, sub = true)
                if (r.grindNote.isNotEmpty()) Body("분쇄도 · ${r.grindNote}", sub = true)
            }
            Section("푸어 ${r.pours.size}번", "총 ${r.total.n()}g") {
                r.pours.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = pour.line)
                    val prev = if (i > 0) r.pours[i - 1].target else 0.0
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(p.at?.let(::clock) ?: "물이\n빠지면", Modifier.width(44.dp), color = pour.acc, style = (if (p.at != null) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall).copy(fontFeatureSettings = TNUM))
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(p.name.ifEmpty { "${i + 1}차 푸어" }, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                Text(p.goal, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TNUM))
                            }
                            Text("+${(p.target - prev).n()}" + (p.targetMax?.let { "~${(it - prev).n()}" } ?: "") + "g 붓기", color = pour.sub, style = MaterialTheme.typography.bodySmall)
                            if (p.tip.isNotEmpty()) Body(p.tip)
                            if (p.after.isNotEmpty()) Body(p.after, sub = true)
                        }
                    }
                }
            }
            Section("드로다운", r.end) { Body(r.drawNote.ifEmpty { "물이 다 빠질 때까지 기다려요. 목표보다 많이 빠르면 한 단계 곱게, 많이 늦으면 한 단계 굵게 맞춰요." }) }
            r.bypass?.let { Section("물 더하기", it.text) { Body("드리퍼를 뺀 서버에 뜨거운 물을 바로 부어요. 내릴 때 화면이 더한 양을 보여 줘요.") } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("위로", { vm.move(r0, -1) }, Modifier.weight(1f), enabled = vm.beside(r0, -1) != null)
                LineButton("아래로", { vm.move(r0, 1) }, Modifier.weight(1f), enabled = vm.beside(r0, 1) != null)
                LineButton("숨기기", { onBack(); vm.hide(r0) }, Modifier.weight(1f))
            }
            if (!r0.ratio) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (r0.own) { LineButton("고치기", { vm.sheet = RecipeSheet.Form(r0, false) }, Modifier.weight(1f)); LineButton("지우기", { ask = true }, Modifier.weight(1f), pour.red) }
                LineButton(if (r0.own) "복사" else "복사해서 내 레시피로", { vm.sheet = RecipeSheet.Form(r, true) }, Modifier.weight(1f))
            }
        }
        MainButton("${r.dose.n()}g으로 내리기", { onBrew(r) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp))
    }
    if (typing) NumberDialog("원두 양", dose.n(), "g", onDone = { v -> if (v != null && v > 0) set(Math.round(v * 10) / 10.0) }, onClose = { typing = false })
    if (ask) AskDialog("이 레시피를 지울까요?", "이 레시피로 내린 기록은 남아요.", "지우기", { onBack(); vm.delete(r0) }, { ask = false })
}

@Composable
private fun Body(s: String, sub: Boolean = false) = if (s.isEmpty()) Unit else Text(s, Modifier.padding(top = 4.dp), color = if (sub) pour.sub else pour.t2, style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph))
