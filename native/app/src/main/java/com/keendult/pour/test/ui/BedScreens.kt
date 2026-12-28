package com.keendult.pour.test.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.BedDesk
import com.keendult.pour.test.data.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val FLOOR = Color(0xFF6CC4FF)
private val EDGES = Color(0xFFFFB454)

/** 모양과 조언이 원뿔 드리퍼 기준임을 작게 알림. 바닥이 평평한 드리퍼는 벽과 바닥이 다르게 남음 */
@Composable
private fun Cone() = Text(whole("V60처럼 원뿔 모양 드리퍼에 맞춘 기능이에요. 바닥이 평평한 드리퍼는 맞지 않을 수 있어요."), color = pour.sub, style = MaterialTheme.typography.bodySmall)

/** 결과와 기록 화면의 칸 */
@Composable
internal fun BedSection(desk: BedDesk, r: Record, all: List<Record>, say: (String) -> Unit) {
    val now by rememberUpdatedState(r)
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) desk.photo(desk.shotUri(), true, now) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? -> if (u != null) desk.photo(u, false, now) }
    AnimatedContent(r.bed?.first, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "bed") { k ->
        if (k == null) Section("베드는 어떤 모양이에요?") { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(whole("물이 다 빠진 뒤 찍어 두면, 다음에 어떻게 부으면 좋을지 알려 줘요."), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            Cone()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("베드 찍기", { try { cam.launch(desk.shotUri()) } catch (_: Exception) { say("카메라 앱을 열지 못했어요") } }, Modifier.weight(1.4f), pour.acc)
                LineButton("앨범", { pick.open(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) { say(NO_ALBUM) } }, Modifier.weight(1f))
            }
        } } else Section(k.title) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(whole(k.text), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            val l = remember(all, r) { r.pastBeds(all) + r }
            if (l.size > 1) Text("같은 레시피로 내린 베드", color = pour.sub, style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (x in l) Thumb(desk, x, x.id == r.id); repeat(4 - l.size) { Spacer(Modifier.weight(1f)) } }
            Todo(k); LineButton("다시 보기", { desk.show(r) }, Modifier.fillMaxWidth())
        } }
    }
}

@Composable
private fun RowScope.Thumb(desk: BedDesk, r: Record, on: Boolean) = Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
    val (k, p) = r.bed ?: return@Column; val b by produceState<ImageBitmap?>(null, p) { value = desk.open(p, true)?.asImageBitmap() }
    val m = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))
    androidx.compose.material3.Surface(m, shape = RoundedCornerShape(10.dp), color = pour.well, border = if (on) BorderStroke(2.dp, pour.acc) else null) { val i = b; if (i != null) Image(i, k.title, contentScale = ContentScale.Crop) else Box(contentAlignment = Alignment.Center) { Side(k, Modifier.fillMaxWidth(.7f)) } }
    Text(if (on) "이번" else SimpleDateFormat("M/d", Locale.KOREAN).format(Date(r.date)), color = if (on) pour.txt else pour.sub, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun Todo(k: Bed) = Column(Modifier.fillMaxWidth().background(pour.card, RoundedCornerShape(12.dp)).padding(14.dp), Arrangement.spacedBy(3.dp)) {
    Text("다음 커피에서 해 볼 것", color = pour.t2, style = MaterialTheme.typography.labelLarge); Text(k.todo, color = pour.txt, style = MaterialTheme.typography.titleMedium); Text(whole(k.how), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
}

/** 옆에서 자른 모양 */
private val CUT = mapOf(Bed.EVEN to "M30 46L36 48H96L102 46L66 100Z", Bed.GAP to "M40 62Q66 76 92 62L66 100ZM17 26L24 28L30 44ZM115 26L108 28L102 44Z", Bed.WALL to "M16 25L32 32Q44 66 66 68Q88 66 100 32L116 25L66 100Z", Bed.DIP to "M30 46L50 48Q60 74 66 74Q74 74 82 48L102 46L66 100Z", Bed.TILT to "M21 32L92 60L66 100Z")
@Composable
private fun Side(k: Bed, modifier: Modifier) { val line = pour.sub; val ground = if (pour.txt.luminance() > .5f) Color(0xFF9A7352) else Color(0xFF4A3020)
    val p = remember(k) { PathParser().parsePathString(CUT.getValue(k)).toPath() }; val v = remember { PathParser().parsePathString("M6 8L66 101L126 8").toPath() }
    Canvas(modifier.aspectRatio(132f / 104)) { withTransform({ scale(size.width / 132, size.width / 132, Offset.Zero) }) { drawPath(p, ground); drawPath(v, line, style = Stroke(3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}

@Composable
fun BedPanel(desk: BedDesk) {
    val kept = remember { arrayOfNulls<Any>(1) }; if (desk.at != null) kept[0] = desk.at
    FullPanel(desk.at != null, { if (desk.at == BedDesk.At.SHOW && !desk.saved) desk.again() else desk.close() }) { Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val at = kept[0]
        Box(Modifier.padding(horizontal = EDGE)) { StageHead(when (at) { BedDesk.At.FIT -> "베드를 원에 맞춰 주세요"; BedDesk.At.LOOK -> "모양을 보고 있어요"; else -> "베드 사진" }, "", desk::close) {} }
        when (at) { BedDesk.At.FIT -> desk.shot?.let { Fit(it, desk::fitted) }; BedDesk.At.LOOK -> desk.cut?.let { Looking(it) }; BedDesk.At.SHOW -> desk.cut?.let { Shown(desk, it) }; else -> {} }
    } }
}

/** 원 가운데에 오는 사진 자리([x], [y])와 확대([z], 1 = 원이 사진의 짧은 쪽에 꽉 참) */
private class Hold(val b: Bitmap) {
    var x by mutableFloatStateOf(b.width / 2f); var y by mutableFloatStateOf(b.height / 2f); var z by mutableFloatStateOf(1f)
    /** 원 지름 [d]일 때 사진 한 점의 크기 */
    fun k(d: Float) = d / min(b.width, b.height) * z
    fun move(dx: Float, dy: Float, by: Float, d: Float) { z = (z * by).coerceIn(.6f, 6f); val k = k(d); x = (x - dx / k).coerceIn(0f, b.width.toFloat()); y = (y - dy / k).coerceIn(0f, b.height.toFloat()) }
    fun cut(n: Int = 720): Bitmap { val o = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val k = k(n.toFloat()); val m = android.graphics.Matrix().apply { postTranslate(-x, -y); postScale(k, k); postTranslate(n / 2f, n / 2f) }
        android.graphics.Canvas(o).run { drawColor(0xFF808080.toInt()); drawBitmap(b, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)) }; return o }
}

@Composable
private fun ColumnScope.Fit(b: Bitmap, onDone: (Bitmap) -> Unit) {
    val h = remember(b) { Hold(b) }; val img = remember(b) { b.asImageBitmap() }; var d by remember { mutableFloatStateOf(1f) }
    val say = @Composable { m: Modifier -> Text(whole("두 손가락으로 키우고 밀어서, 종이 필터의 가장자리를 원에 맞춰요."), m, color = pour.t2, style = MaterialTheme.typography.bodyMedium) }
    val photo = @Composable { m: Modifier -> Canvas(m.fillMaxWidth().clipToBounds().onSizeChanged { d = min(it.width, it.height) * .9f }.pointerInput(b) { detectTransformGestures { _, pan, zoom, _ -> h.move(pan.x, pan.y, zoom, d) } }.semantics { contentDescription = "베드 사진. 원에 맞추는 중" }) {
        val k = h.k(d); val c = center; drawRect(Color(0xFF14171C))
        withTransform({ translate(c.x - h.x * k, c.y - h.y * k); scale(k, k, Offset.Zero) }) { drawImage(img, filterQuality = FilterQuality.Medium) }
        val hole = Path().apply { fillType = PathFillType.EvenOdd; addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size)); addOval(androidx.compose.ui.geometry.Rect(c, d / 2)) }
        drawPath(hole, Color.Black.copy(alpha = .55f)); drawCircle(Color.White, d / 2, c, style = Stroke(3.dp.toPx()))
    } }
    // 책처럼 꺾으면 사진은 왼쪽 면, 글은 오른쪽 면
    if (LocalHinge.current?.book == true) TwoPage(Modifier.weight(1f), { photo(Modifier.weight(1f)) }) { say(Modifier) } else { say(Modifier.padding(horizontal = EDGE).padding(bottom = 10.dp)); photo(Modifier.weight(1f)) }
    Bottom {
        for ((i, s, by) in listOf(Triple(Ico.minus, "사진 작게", 1 / 1.08f), Triple(Ico.plus, "사진 크게", 1.08f))) PressBox({ h.move(0f, 0f, by, d) }, Modifier.size(50.dp), shape = CircleShape, color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) { Box(contentAlignment = Alignment.Center) { Glyph(i, s, 22.dp) } }
        MainButton("이대로 보기", { onDone(h.cut()) }, Modifier.weight(1f))
    }
}

@Composable
private fun ColumnScope.Looking(b: Bitmap) = Box(Modifier.weight(1f).fillMaxWidth().padding(EDGE), Alignment.Center) { Image(remember(b) { b.asImageBitmap() }, "베드 사진", Modifier.widthIn(max = 520.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))) }

@Composable
private fun ColumnScope.Shown(desk: BedDesk, b: Bitmap) {
    val look = desk.look; val k = desk.bed; val line = remember(b) { Animatable(0f) }; LaunchedEffect(b) { line.animateTo(1f, tween(900)) }; val seen = look?.clear == true; var drop by remember { mutableStateOf(false) }
    Pages(Modifier.weight(1f), {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Box(Modifier.widthIn(max = 520.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))) {
            Image(remember(b) { b.asImageBitmap() }, "베드 사진", Modifier.fillMaxSize())
            if (seen) Canvas(Modifier.fillMaxSize()) { val w = 2.5.dp.toPx()
                fun path(v: FloatArray) = Path().apply { for (i in v.indices) { val t = 2 * PI.toFloat() * i / v.size; val x = center.x + size.width / 2 * v[i] * cos(t); val y = center.y + size.width / 2 * v[i] * sin(t); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
                for ((v, c) in listOf(look!!.floor to FLOOR, look.rim to EDGES)) { val p = path(v); val m = PathMeasure().apply { setPath(p, true) }; val o = Path(); m.getSegment(0f, m.length * line.value, o, true); drawPath(o, Color.Black.copy(alpha = .35f), style = Stroke(w * 2)); drawPath(o, c, style = Stroke(w, join = StrokeJoin.Round)) }
            }
        } }
        if (seen) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Mark(FLOOR, "바닥 가루의 끝"); Mark(EDGES, "가루가 묻은 끝") }
        else if (look != null) Text(whole("그림자나 거품 때문에 경계가 또렷하지 않아요. 물이 다 빠진 뒤 바로 위에서 찍으면 더 잘 보여요."), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
    }) {
        if (k == null) {
            Text("어떤 모양에 가까워요?", color = pour.txt, style = MaterialTheme.typography.titleMedium); Text(whole("사진만으로는 분명하지 않아요. 눈으로 본 모양을 골라 주세요."), color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            for (x in Bed.entries) PressBox({ desk.choose(x) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) { Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Side(x, Modifier.width(56.dp)); Column(Modifier.weight(1f)) { Text(x.title, style = MaterialTheme.typography.titleSmall); Text(whole(x.text), color = pour.sub, style = MaterialTheme.typography.bodySmall) } } }
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Text(k.title, color = pour.txt, style = MaterialTheme.typography.titleLarge); Text(whole(k.text), color = pour.t2, style = MaterialTheme.typography.bodyMedium) }; Side(k, Modifier.width(92.dp)) }
            Todo(k)
            Cone()
            if (!desk.saved) Text("사진으로 짐작한 거라 틀릴 수 있어요. 사진은 이 폰에만 남아요.", color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (k != null) Bottom {
        if (desk.saved) { LineButton("사진 빼기", { drop = true }, Modifier.weight(1f)); MainButton("닫기", desk::close, Modifier.weight(1f)) }
        else { LineButton("모양이 달라요", { desk.choose(null) }, Modifier.weight(1f)); MainButton("기록에 남기기", desk::keep, Modifier.weight(1.2f)) }
    }
    if (drop) AskDialog("베드 사진을 뺄까요?", "이 기록의 베드 모양과 사진이 지워져요. 추출 기록은 남아요.", "빼기", desk::drop) { drop = false }
}
@Composable
private fun Mark(c: Color, s: String) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Canvas(Modifier.size(14.dp)) { drawCircle(c, size.minDimension / 2); drawCircle(Color.Black.copy(alpha = .3f), size.minDimension / 2, style = Stroke(1.dp.toPx())) }; Text(s, color = pour.t2, style = MaterialTheme.typography.bodySmall) }
