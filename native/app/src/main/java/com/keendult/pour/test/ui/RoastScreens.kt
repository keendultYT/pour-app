package com.keendult.pour.test.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.CardDesk
import com.keendult.pour.test.CardDraft
import com.keendult.pour.test.ShelfViewModel
import com.keendult.pour.test.data.*

/** 로스터리 권장 레시피 넣기 (시안: pour-guide mock/roaster-recipe) */
private class Ways(val shoot: () -> Unit, val album: () -> Unit, val link: () -> Unit, val hand: () -> Unit)

@Composable
private fun ways(desk: CardDesk, card: RoastCard?, onCard: (RoastCard?) -> Unit, say: (String) -> Unit): Ways {
    val now by rememberUpdatedState(card); val put by rememberUpdatedState(onCard); var typing by rememberSaveable { mutableStateOf(false) }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) desk.photo(desk.shotUri(), true, now) { c -> put(c) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? -> if (u != null) desk.photo(u, false, now) { c -> put(c) } }
    if (typing) LinkDialog(card?.url.orEmpty(), { u -> val c = (now ?: RoastCard()).copy(url = u); put(c.takeIf { !it.empty }) }) { typing = false }
    return Ways(
        { desk.wake(); try { cam.launch(desk.shotUri()) } catch (_: Exception) { say("카메라 앱을 열지 못했어요") } },
        { desk.wake(); pick.open(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) { say(NO_ALBUM) } }, { typing = true }, { desk.hand(now) { c -> put(c) } },
    )
}

@Composable
private fun LinkDialog(first: String, onDone: (String) -> Unit, onClose: () -> Unit) {
    var v by rememberSaveable { mutableStateOf(first) }; val u = webUrl(v)
    AlertDialog(
        onClose, containerColor = pour.card, title = { Text("링크 붙여 넣기", style = MaterialTheme.typography.titleMedium) },
        text = { Column { Field("", v, { v = it }, hint = "로스터리 상품 페이지나 영상 주소", max = 600); Note(if (v.isNotBlank() && u == null) "웹 주소를 찾지 못했어요. 주소를 다시 확인해 주세요." else "링크는 그대로 저장해 두고, 누르면 그 페이지가 열려요.", warn = v.isNotBlank() && u == null) } },
        confirmButton = { TextButton({ onDone(u.orEmpty()); onClose() }, enabled = u != null || v.isBlank() && first.isNotEmpty()) { Text(if (v.isBlank() && first.isNotEmpty()) "빼기" else "넣기") } }, dismissButton = { TextButton(onClose) { Text("취소", color = pour.t2) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WayRow(w: Ways, link: Boolean = true) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), maxItemsInEachRow = if (link) 2 else 3) {
    @Composable fun one(i: ImageVector, s: String, f: () -> Unit) = PressBox(f, Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Glyph(i, null, 22.dp, pour.t2); Text(s, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false) }
    }
    one(Ico.cam, "찍기", w.shoot); one(Ico.receipt, "앨범", w.album); if (link) one(Ico.link, "링크", w.link); one(Ico.pen, "직접 적기", w.hand)
}

@Composable
private fun Host(c: RoastCard, say: (String) -> Unit) {
    val uri = LocalUriHandler.current
    PressBox({ webUrl(c.url)?.let { try { uri.openUri(it) } catch (_: Exception) { say("이 링크를 열 수 있는 앱이 없어요") } } }, Modifier.fillMaxWidth(), color = androidx.compose.ui.graphics.Color.Transparent, contentColor = pour.txt) { Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Glyph(Ico.link, null, 20.dp, pour.acc); Text(c.host, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("열기", color = pour.acc, style = MaterialTheme.typography.labelLarge) } }
}

/** 등록 창의 칸. [again] = 같은 원두에 전에 넣은 것을 이어 쓰는 중 */
@Composable
internal fun RoastSlot(desk: CardDesk, card: RoastCard?, again: Boolean, onCard: (RoastCard?) -> Unit, say: (String) -> Unit) {
    val w = ways(desk, card, onCard, say)
    AnimatedContent(card, transitionSpec = { (fadeIn() + scaleIn(spring(.6f, 500f), .96f)) togetherWith fadeOut() using SizeTransform(false) }, contentKey = { it != null }, label = "slot") { kept ->
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) { Column(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp)) {
            val c = if (kept == null) null else card ?: kept
            if (c == null) { Text("카드나 상품 페이지의 레시피를 넣어 두면, 이 원두를 내릴 때 바로 꺼내 써요.", color = pour.sub, style = MaterialTheme.typography.bodySmall); WayRow(w) }
            else {
                if (again) Text("지난번에 같은 원두에 넣은 레시피예요", color = pour.acc, style = MaterialTheme.typography.labelLarge)
                if (c.numbers) { Text(c.line.ifEmpty { "적어 둔 레시피" }, style = MaterialTheme.typography.titleSmall); Text(steps(c), color = pour.sub, style = MaterialTheme.typography.bodySmall) }
                if (c.url.isNotEmpty()) Host(c, say)
                if (!c.numbers) { Text("숫자도 넣어 두면 저울이 따라가며 알려 줘요.", color = pour.sub, style = MaterialTheme.typography.bodySmall); WayRow(w, false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (c.numbers) LineButton("고치기", w.hand, Modifier.weight(1f)); LineButton(if (c.url.isEmpty()) "링크 넣기" else "링크 고치기", w.link, Modifier.weight(1f)); LineButton("빼기", { onCard(null) }) }
            }
        } }
    }
}
private fun steps(c: RoastCard) = listOf(if (c.pours.isEmpty()) "붓는 순서 없음" else "${c.pours.size}번 붓기", c.ends.let { if (it.isEmpty()) "" else "${it}에 끝" }, c.grind.let { if (it.isEmpty()) "" else "분쇄도 $it" }, c.drip).filter { it.isNotEmpty() }.joinToString(" · ")

/** 원두 화면의 칸 */
@Composable
internal fun RoastSection(vm: ShelfViewModel, b: Bean, onRoast: (Bean) -> Unit) {
    val c = b.card; val desk = vm.cards; val put: (RoastCard?) -> Unit = { x -> vm.shelf.edit(b.id) { it.copy(card = x) } }; val w = ways(desk, c, put, vm::say); var drop by rememberSaveable(b.id) { mutableStateOf(false) }
    Section("로스터리 권장 레시피", if (c?.pours?.isNotEmpty() == true) "${c.pours.size}번 붓기" else "") { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (c == null) {
            val all by vm.shelf.beans.collectAsStateWithLifecycle(); val old = lastCard(all, b.name, b.roaster, b.id)
            Text(if (old != null) "같은 원두에 넣어 둔 레시피가 있어요." else "카드나 상품 페이지의 레시피를 넣어 두면, 이 원두를 내릴 때 바로 꺼내 써요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
            if (old != null) LineButton("지난번 레시피 넣기", { put(old) }, Modifier.fillMaxWidth()); WayRow(w); return@Column
        }
        if (c.numbers) {
            Three(listOfNotNull(c.dose?.let { "원두" to "${it.n()}g" }, c.total?.let { "물" to "${it.n()}g" }, c.temp.ifEmpty { null }?.let { "물 온도" to it }))
            if (c.pours.isNotEmpty()) PourTable(c)
            val more = listOf("분쇄도" to c.grind, "드리퍼" to c.drip, "끝나는 시간" to c.ends).filter { it.second.isNotEmpty() }
            if (more.isNotEmpty()) Text(more.joinToString(" · ") { "${it.first} ${it.second}" }, color = pour.t2, style = MaterialTheme.typography.bodySmall)
        }
        if (c.url.isNotEmpty()) Host(c, vm::say)
        if (!c.numbers) { Text("숫자도 넣어 두면 저울이 따라가며 알려 줘요.", color = pour.sub, style = MaterialTheme.typography.bodySmall); WayRow(w, false) }
        else if (c.recipe(b) != null) MainButton("이대로 내리기", { onRoast(b) }, Modifier.fillMaxWidth())
        else Text("원두 양과 붓는 순서를 적으면 저울이 따라가며 알려 줘요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.numbers) LineButton("고치기", w.hand, Modifier.weight(1f)) else LineButton("링크 고치기", w.link, Modifier.weight(1f)); if (desk.has(c)) LineButton("원본 보기", { desk.show(c) }, Modifier.weight(1f)) else if (c.url.isEmpty()) LineButton("링크 넣기", w.link, Modifier.weight(1f)); LineButton("빼기", { drop = true })
        }
    } }
    if (drop) AskDialog("권장 레시피를 뺄까요?", "이 원두에 넣어 둔 숫자와 사진, 링크가 빠져요. 추출 기록은 남아요.", "빼기", { put(null) }) { drop = false }
}
@Composable
private fun PourTable(c: RoastCard) = Column { val wide = (if (c.pours.drop(1).any { it.first == null }) 62.dp else 38.dp) * androidx.compose.ui.platform.LocalDensity.current.fontScale; c.pours.forEachIndexed { i, (t, g) ->
    if (i > 0) HorizontalDivider(color = pour.line)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { val num = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM)
        Text(if (i == 0) "0:00" else t?.let(::clock) ?: "물 빠지면", Modifier.width(wide), color = pour.sub, style = num, maxLines = 1); Text(if (i == 0) "뜸" else "${i + 1}차", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall); Text("${g.n()}g까지", style = num, maxLines = 1) }
} }

/** 레시피북 맨 위: 내리기로 고른 원두의 권장 레시피 */
@Composable
internal fun RoastOffer(r: Recipe, modifier: Modifier = Modifier, onClick: () -> Unit) = PressBox(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.5.dp, pour.acc)) {
    Row(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text("이 원두의 로스터리 권장", color = pour.acc, style = MaterialTheme.typography.labelLarge); Text(r.name.substringAfter(" · "), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOf("원두 ${r.dose.n()}g", "물 ${r.total.n()}g", r.tempText, "${r.pours.size}번 붓기").filter { it.isNotEmpty() }.joinToString(" · "), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    }; Glyph(Ico.next, null, 20.dp, pour.sub) }
}

@Composable
fun RoastPanels(desk: CardDesk) {
    val kept = remember { arrayOfNulls<Any>(3) }; if (desk.at != null) { kept[0] = desk.at; kept[1] = desk.draft; kept[2] = desk.shot }
    FullPanel(desk.at != null, desk::close) { Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val b = kept[2] as? android.graphics.Bitmap; val d = kept[1] as? CardDraft; val at = kept[0]
        Box(Modifier.padding(horizontal = EDGE)) { StageHead(when (at) { CardDesk.At.READ -> if (desk.hits.isEmpty()) "레시피 읽는 중" else "숫자를 찾았어요"; CardDesk.At.PIC -> "원본 사진"; else -> "로스터리 권장 레시피" }, "", desk::close, true) {} }
        when (at) {
            CardDesk.At.READ -> if (b != null) ReadingPhoto(b, "로스터리 레시피 사진", desk::close, desk.hits)
            CardDesk.At.PIC -> if (b != null) Image(remember(b) { b.asImageBitmap() }, "원본 사진", Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentScale = ContentScale.Fit)
            else -> if (d != null) Form(desk, d, b)
        }
    } }
}
@Composable
private fun ColumnScope.Form(desk: CardDesk, d: CardDraft, b: android.graphics.Bitmap?) {
    fun miss(s: String) = d.read && s.isBlank()
    var big by remember { mutableStateOf(false) }
    Pages(Modifier.weight(1f), {
        if (desk.note.isNotEmpty()) Note(desk.note)
        if (b != null) PressBox({ big = !big }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = pour.well) { Image(remember(b) { b.asImageBitmap() }, if (big) "사진 줄이기" else "사진 크게 보기", Modifier.fillMaxWidth().then(if (big) Modifier.aspectRatio((b.width.toFloat() / b.height).coerceAtLeast(.4f)) else Modifier.height(132.dp)).clip(RoundedCornerShape(12.dp)), contentScale = if (big) ContentScale.Fit else ContentScale.Crop) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("원두", d.dose, { d.dose = it }, Modifier.weight(1f), unit = "g", number = true, hot = miss(d.dose)); Field("물", if (d.rows.any { (it.second.num() ?: 0.0) > 0 }) d.rows.last { (it.second.num() ?: 0.0) > 0 }.second else d.water, { d.water = it }, Modifier.weight(1f), unit = "g", number = true, hot = miss(d.water)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("물 온도", d.temp, { d.temp = it }, Modifier.weight(1f), hint = "예: 93℃", max = 20, hot = miss(d.temp)); Field("끝나는 시간", d.end, { d.end = it }, Modifier.weight(1f), hint = "예: 2:40", max = 11, hot = miss(d.end)) }
        Field("분쇄도", d.grind, { d.grind = it }, hint = "예: 중간 굵기, C40 24클릭", max = 40, hot = miss(d.grind)); Field("드리퍼", d.drip, { d.drip = it }, hint = "예: V60", max = 40, hot = miss(d.drip))
    }) {
        Label("붓는 순서 · 시작 시간과 그때까지 부은 양")
        d.rows.forEachIndexed { i, (t, g) -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(if (i == 0) "뜸" else "${i + 1}차", Modifier.width(34.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
            if (i == 0) Text("0:00", Modifier.weight(1f).padding(start = 14.dp), color = pour.sub, style = MaterialTheme.typography.bodyLarge) else Field("", t, { d.rows[i] = it to g }, Modifier.weight(1f), hint = "물 빠지면", max = 5)
            Field("", g, { d.rows[i] = t to it }, Modifier.weight(1f), hint = "누적", unit = "g", number = true, hot = d.read && g.isBlank())
            if (d.rows.size > 1) IconButton({ d.rows.removeAt(i) }, Modifier.width(36.dp)) { Glyph(Ico.close, "${i + 1}번째 붓기 빼기", 18.dp, pour.sub) }
        } }
        LineButton("붓기 더하기", d::add, Modifier.fillMaxWidth())
        Text("아는 것만 적어도 돼요. 사진은 폰 안에서만 읽고 이 폰에만 남아요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        if (d.error.isNotEmpty()) Note(d.error, warn = true)
    }
    Bottom { MainButton("이 원두에 넣기", desk::keep, Modifier.weight(1f)) }
}
