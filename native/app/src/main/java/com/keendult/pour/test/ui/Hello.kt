package com.keendult.pour.test.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.R
import com.keendult.pour.test.ScaleUi
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.ScaleState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 처음 연 사람에게 보이는 안내 (시안 mock/start-keep). 기록이나 저울이 이미 있으면 안 나옴 */
enum class First { WAIT, HELLO, SCALE, OFF }

class HelloActs(
    val scale: () -> Unit = {}, val book: () -> Unit = {}, val restore: () -> Unit = {}, val back: () -> Unit = {},
    /** 권한 묻기 */ val ask: () -> Unit = {}, /** 폰의 앱 설정 */ val phone: () -> Unit = {}, /** 블루투스 켜기 */ val blue: () -> Unit = {}, /** 저울 화면으로 */ val done: () -> Unit = {}, /** 폰의 위치 켜기 */ val place: () -> Unit = {},
)

@Composable
fun HelloScreen(act: HelloActs) = Box(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing), Alignment.TopCenter) {
    BoxWithConstraints(Modifier.widthIn(max = 520.dp).fillMaxSize()) {
        val h = maxHeight
        Column(Modifier.fillMaxSize().scrolls().heightIn(min = h).padding(horizontal = 20.dp).padding(top = if (h > 700.dp) 72.dp else 24.dp, bottom = 12.dp)) {
            // 폰 화면에 보이는 앱 아이콘 그대로
            Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0xFF14171C)), Alignment.Center) { Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(96.dp)) }
            Text("안녕하세요,\n어떻게 내리세요?", Modifier.padding(top = 20.dp), color = pour.txt, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("나중에 설정에서 바꿀 수 있어요.", Modifier.padding(top = 8.dp, bottom = 24.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            Way(Ico.scale, "블루투스 저울로", "무게와 시간을 보면서 내리고 기록이 저절로 남아요", act.scale)
            Spacer(Modifier.height(10.dp))
            Way(Ico.recipes, "저울 연결 없이", "레시피를 책처럼 한 장씩 넘기면서 타이머에 맞춰 내려요", act.book)
            Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
            TextButton(act.restore, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("쓰던 기록 불러오기", color = pour.txt, style = MaterialTheme.typography.titleSmall) }
        }
    }
}

@Composable
private fun Way(i: ImageVector, t: String, sub: String, f: () -> Unit) = PressBox(f, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) {
    Row(Modifier.heightIn(min = 96.dp).padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Glyph(i, null, 34.dp, pour.acc)
        Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleMedium); Text(whole(sub), color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        Glyph(Ico.next, null, 20.dp, pour.sub)
    }
}

/** 첫 저울 연결: 권한 → 찾는 중 → 연결됨. 원은 저울 화면과 같은 자리 */
@Composable
fun FirstScale(s: ScaleState, ui: ScaleUi, time: () -> Double, /** 권한 */ ok: Boolean, /** 물었는데 안 켰음 */ no: Boolean, /** 폰 블루투스 */ on: Boolean, act: HelloActs) {
    BackHandler(onBack = act.back)
    var list by remember { mutableStateOf(false) }
    val linked = s.link == Link.ON; val near = Build.VERSION.SDK_INT >= 31; val perm = if (near) "근처 기기" else "위치"
    val dark = ok && on && !linked && s.link == Link.OFF && s.placeOff; val finding = ok && on && !linked && !dark
    val word = when { !ok && no -> "권한이\n꺼져 있어요"; !ok -> "저울을\n켜 주세요"; !on -> "블루투스가\n꺼져 있어요"; dark -> "위치가\n꺼져 있어요"; s.link == Link.CONNECTING -> "저울에\n연결하고 있어요"; else -> "저울을\n찾고 있어요" }
    val (big, small) = when {
        linked -> "${s.label}에 연결됐어요" to "다음부터는 저울만 켜면 저절로 붙어요"
        !ok && no -> "$perm 권한을 켜 주세요" to if (near) "저울을 찾을 때만 써요. 위치는 보지 않아요." else "저울을 찾을 때만 써요. 어디 있는지는 저장하지 않아요."
        !ok -> "켜면 저절로 붙어요" to "저울을 찾으려면 $perm 권한이 필요해요"
        !on -> "폰의 블루투스를 켜 주세요" to "저울은 블루투스로 무게를 보내요"
        dark -> "폰의 위치를 켜 주세요" to "이 폰은 위치가 켜져 있어야 저울이 보여요. 어디 있는지는 저장하지 않아요."
        else -> "저울을 켜 주세요" to "켜져 있으면 몇 초 안에 붙어요"
    }
    val head = @Composable { StageHead("저울 연결", "", act.back, back = true) }
    val dial = @Composable { m: Modifier -> if (linked) Dial(ui, time, m) else WordDial(word, finding, m) }
    val say = @Composable { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(big, color = pour.acc, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center); Text(whole(small), color = pour.t2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    } }
    val foot = @Composable { Column(Modifier.widthIn(max = 440.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        val w = Modifier.fillMaxWidth()
        when {
            linked -> { MainButton("첫 레시피 내려 보기", act.book, w); LineButton("저울만 볼게요", act.done, w) }
            !ok -> { MainButton(if (no) "폰 설정 열기" else "저울 찾기", if (no) act.phone else act.ask, w); Plain(if (no) "저울 없이 시작하기" else "나중에 연결하기", if (no) act.book else act.done) }
            !on -> { MainButton("블루투스 켜기", act.blue, w); Plain("나중에 연결하기", act.done) }
            dark -> { MainButton("위치 켜기", act.place, w); Plain("나중에 연결하기", act.done) }
            else -> { Plain("지원 저울 보기") { list = true }; Plain("나중에 연결하기", act.done) }
        }
    } }
    Box(Modifier.fillMaxSize().background(pour.bg)) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { StageFrame(head, { Spacer(Modifier.height(STAGE_LINE)) }, dial, { }, { }, { m, _ -> Column(m.scrolls(), Arrangement.spacedBy(24.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { say(); foot() } }) {
            if (maxWidth > maxHeight && maxWidth >= 560.dp) Row(Modifier.fillMaxSize().padding(horizontal = EDGE).padding(bottom = 10.dp), Arrangement.spacedBy(20.dp)) {
                dial(Modifier.padding(top = 10.dp).fillMaxHeight().align(Alignment.CenterVertically))
                Column(Modifier.weight(1f).fillMaxHeight()) { head(); Column(Modifier.weight(1f).fillMaxWidth().scrolls(), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { say(); foot() } }
            } else Column(Modifier.fillMaxSize().padding(horizontal = EDGE).padding(bottom = 12.dp)) {
                head(); Spacer(Modifier.height(STAGE_LINE + STAGE_GAP))
                Stand { dial(Modifier.size(stageDial())); Column(Modifier.weight(1f).fillMaxWidth().scrolls().padding(top = 12.dp)) { say() }; foot() }
            }
        } }
        BottomPanel(list, { list = false }) {
            PanelTitle("지원 저울")
            Note(com.keendult.pour.test.scale.SUPPORTED.joinToString(" · "))
        }
    }
}

@Composable
private fun Plain(t: String, f: () -> Unit) = TextButton(f, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(t, color = pour.txt, style = MaterialTheme.typography.titleSmall) }

/** 숫자 대신 말이 들어가는 원. [spin] = 찾는 동안 주황 점이 링을 돎 */
@Composable
private fun WordDial(word: String, spin: Boolean, modifier: Modifier) {
    val c = pour
    val turn = if (spin) rememberInfiniteTransition(label = "find").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "turn") else null
    BoxWithConstraints(modifier.aspectRatio(1f).clearAndSetSemantics { testTag = "dial"; contentDescription = word.replace('\n', ' ') }, Alignment.Center) {
        val d = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / 300f; fun at(a: Double) = center + Offset((137 * k * cos(a)).toFloat(), (137 * k * sin(a)).toFloat())
            drawCircle(c.ring, 149 * k)
            for (i in 0 until 72) drawCircle(c.dotOff, (if (i % 6 == 0) 2.6f else 1.7f) * k, at(i / 72.0 * 2 * PI - PI / 2))
            if (turn != null) drawCircle(c.acc, 6.5f * k, at(turn.value * 2 * PI - PI / 2))
            drawCircle(c.disc, 122 * k); drawCircle(c.dialLine, 122 * k, style = Stroke(k))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { word.split('\n').forEach { DialText(it, d * .073f, c.dialText, FontWeight.SemiBold) } }
    }
}
