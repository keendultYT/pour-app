package com.keendult.pour.test.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.data.Goal
import com.keendult.pour.test.data.Judged
import com.keendult.pour.test.tight

// 오늘의 목표 (시안: pour-guide mock/daily-goal)

/** 결과 화면에 보일 것. [beans] = 지금까지 모은 콩 · [mine] = 이번에 하나 모음 */
class GoalEnd(val goal: Goal, val judged: Judged, val beans: Int, val mine: Boolean, val demo: Boolean)

@Composable
private fun Choice(tag: String, title: String, why: String, on: Boolean?, modifier: Modifier = Modifier, f: () -> Unit) = PressBox(
    f, modifier.fillMaxWidth().then(if (on != null) Modifier.semantics { selected = on } else Modifier), shape = RoundedCornerShape(14.dp), color = if (on == true) pour.acc.copy(alpha = .1f) else pour.card, contentColor = pour.txt, border = BorderStroke(if (on == true) 1.5.dp else 1.dp, if (on == true) pour.acc else pour.line),
) {
    Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Glyph(Ico.flag, null, 22.dp, pour.acc)
        Column(Modifier.weight(1f)) {
            if (tag.isNotEmpty()) Text(tag, color = pour.acc, style = MaterialTheme.typography.labelMedium)
            Text(title, style = MaterialTheme.typography.titleSmall); Text(why, color = pour.sub, style = MaterialTheme.typography.bodySmall)
        }
        if (on == null) Glyph(Ico.next, null, 18.dp, pour.sub) else if (on) Glyph(Ico.check, null, 20.dp, pour.acc)
    }
}

/** 계량 화면의 목표 칸 */
@Composable
internal fun GoalCard(g: Goal?, modifier: Modifier = Modifier, f: () -> Unit) = if (g == null) Choice("", "목표 없이 내려요", "누르면 다시 고를 수 있어요", null, modifier, f) else Choice("오늘의 목표", g.title, g.why, null, modifier, f)

@Composable
internal fun ColumnScope.GoalPicker(l: List<Goal>, now: Goal?, pick: (Goal?) -> Unit) {
    PanelTitle("오늘의 목표")
    Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { l.forEach { g -> Choice("", g.title, g.why, g.aim == now?.aim) { pick(g) } }; LineButton("목표 없이 내리기", { pick(null) }, Modifier.fillMaxWidth()) }
}

/** 붓는 화면: 목표 이름과 채워지는 콩 */
@Composable
internal fun GoalPips(g: Goal, k: Int, modifier: Modifier = Modifier) = Row(modifier.clearAndSetSemantics { contentDescription = "오늘의 목표 ${g.title}, ${g.n}개 중 ${k}개 채움" }, Arrangement.spacedBy(if (g.n > 5) 2.dp else 5.dp, Alignment.End), Alignment.CenterVertically) {
    val c = pour; val pc = plantColors(c); val small = g.n > 5
    if (!tight(230 + g.n * if (small) 17 else 23)) Text(g.short, Modifier.weight(1f, false).padding(end = 3.dp), color = c.txt, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    repeat(g.n) { i ->
        val on = i < k; val a = remember { Animatable(if (on) 1f else 0f) }
        LaunchedEffect(on) { if (on) a.animateTo(1f, spring(dampingRatio = .4f, stiffness = 320f)) else a.snapTo(0f) }
        Canvas(Modifier.size(if (small) 12.dp else 18.dp, if (small) 16.dp else 24.dp)) {
            val z = size.height / 80; translate(size.width / 2, size.height / 2) { scale(z, Offset.Zero) { beanRing(16f, c.dotOff); if (a.value > 0) coffeeBean(pc, 0f, 0f, 16f, a.value, 1f, .4f) } }
        }
    }
}

/** 결과 화면의 목표 칸 */
@Composable
internal fun GoalResult(e: GoalEnd, s: Reel?, modifier: Modifier = Modifier) = Surface(modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, RoundedCornerShape(16.dp), pour.card, pour.txt, border = BorderStroke(1.dp, pour.line)) {
    val c = pour; val pc = plantColors(c); val inJar = if (e.beans == 0) 0 else (e.beans - 1) % Goal.CUP + 1; val cups = (e.beans - inJar) / Goal.CUP
    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Canvas(Modifier.size(76.dp, 82.dp)) { val z = size.width / 92; translate(size.width / 2, 10 * z) { scale(z, Offset.Zero) { jar(inJar, if (e.mine && s != null) (s.t - 1.2f) / .5f else 1f, pc, c.txt, c.dotOff) } } }
        Column(Modifier.weight(1f)) {
            Text("오늘의 목표 · ${e.goal.title}", color = if (e.judged.ok) c.acc else c.sub, style = MaterialTheme.typography.labelMedium)
            Text(if (e.judged.ok) "이뤘어요" else "다음에 한 번 더 해봐요", style = MaterialTheme.typography.titleMedium)
            Text(e.judged.text, color = c.t2, style = MaterialTheme.typography.bodyMedium)
            val next = if (cups == 0) "열 알이면 한 잔" else "열 알이면 ${com.keendult.pour.test.data.cupName(cups + 1)}"
            val t = if (e.demo) "체험 저울이라 콩은 모으지 않아요" else if (e.mine) (if (inJar == Goal.CUP) "콩 열 알을 다 모았어요" else "콩 ${inJar}알 · $next") else if (e.beans > 0 && !e.judged.ok) "모은 콩은 그대로예요" else ""
            if (t.isNotEmpty()) Text(t, color = c.sub, style = MaterialTheme.typography.bodySmall)
        }
    }
}
