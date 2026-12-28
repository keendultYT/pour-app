package com.keendult.pour.test

import com.keendult.pour.test.ailink.base
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.*
import com.keendult.pour.test.scale.Game
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * 기기 크기마다 주요 화면을 모두 열어 보고, 시스템 바에 가림 · 잘림 · 글자 넘침 · 겹침을 찾음.
 * 문제가 있는 화면은 build/shots/dev_*.png로 남김 (환경 변수 DEV_ALL=1이면 모두).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class)
abstract class DeviceWalk {
    private val folds = androidx.window.testing.layout.WindowLayoutInfoPublisherRule()
    val rule = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(folds).around(rule)
    /** 접힌 줄 (px). 여기에 글자나 버튼이 걸치면 안 됨 */
    private var bend: Rect? = null
    private val dials = LinkedHashMap<String, Rect>()
    private inline fun <reified T : androidx.lifecycle.ViewModel> of() = ViewModelProvider(rule.activity)[T::class.java]
    private val app get() = of<ShelfViewModel>().getApplication<PourApp>()
    private var safe = Rect.Zero; private var dev = ""; private val found = LinkedHashMap<String, MutableSet<String>>(); private var under = emptySet<Int>(); private var pages = 0
    private fun pass(sec: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((sec * 10).toInt()) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(5); pass(.1) }; error("$dev $what") }
    @After fun back() = appFont(1f)

    // ---------- 검사 ----------
    private fun all() = rule.onAllNodes(SemanticsMatcher("all") { true }, true).fetchSemanticsNodes()
    private fun up(n: SemanticsNode) = generateSequence(n.parent) { it.parent }
    private fun full(n: SemanticsNode) = Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat()))
    private fun text(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
    private fun words(n: SemanticsNode): String = text(n) ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") ?: n.children.firstNotNullOfOrNull { c -> words(c).ifEmpty { null } } ?: ""
    private fun page(name: String) {
        pages++; val bad = found.getOrPut(name) { linkedSetOf() }
        val l = all().filter { n -> n.id !in under && (sequenceOf(n) + up(n)).none { SemanticsActions.Dismiss in it.config && SemanticsProperties.LiveRegion in it.config } }   // 잠깐 뜨는 알림은 뺌
        fun rolls(n: SemanticsNode, k: SemanticsPropertyKey<ScrollAxisRange>) = up(n).any { k in it.config }
        val V = SemanticsProperties.VerticalScrollAxisRange; val H = SemanticsProperties.HorizontalScrollAxisRange
        val tap = l.filter { SemanticsActions.OnClick in it.config && it.size.width > 0 && !(it.size.width >= safe.width && it.size.height >= safe.height) }; val txt = l.filter { text(it)?.isNotBlank() == true }
        for (n in l.filter { V in it.config && it.size.width > 0 && it.size.height > 0 }) if (n.boundsInRoot.bottom > safe.bottom + 2 || n.boundsInRoot.top < safe.top - 2) bad += "미는 칸이 시스템 바 밑으로 ${(n.boundsInRoot.bottom - safe.bottom) / 2}dp"
        for (n in (tap + txt).distinctBy { it.id }) {
            val f = full(n); val b = n.boundsInRoot; val v = rolls(n, V); val h = rolls(n, H); val w = "'${words(n).take(24)}'"
            if (!v && (f.bottom > safe.bottom + 2 || f.top < safe.top - 2)) bad += "$w 위아래로 화면이나 시스템 바에 가림 (${((f.bottom - safe.bottom) / 2).toInt()}dp)"
            if (!h && (f.right > safe.right + 2 || f.left < safe.left - 2)) bad += "$w 옆으로 넘침"
            if (!v && !h && (f.height - b.height > 3 || f.width - b.width > 3)) bad += "$w 잘림 ${((f.height - b.height) / 2).toInt()}dp · ${((f.width - b.width) / 2).toInt()}dp"
        }
        bend?.let { h -> for (n in (tap + txt).distinctBy { it.id }) n.boundsInRoot.let { b ->
            val cross = if (h.width > h.height) !rolls(n, V) && b.top < h.top - 2 && b.bottom > h.bottom + 2 else b.left < h.left - 2 && b.right > h.right + 2
            if (cross && !(n in tap && txt.any { t -> up(t).any { it.id == n.id } } && n.size.width > h.width * 3 && n.size.height > 400)) bad += "'${words(n).take(24)}' 접힌 줄에 걸침"
        } }
        l.filter { it.config.getOrNull(SemanticsProperties.TestTag) == "dial" }.forEach { dials[name] = full(it) }
        for (n in txt) {
            val r = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r); val t = r.firstOrNull() ?: continue; val w = "'${text(n)!!.take(24)}'"
            val cut = (0 until t.lineCount).any { t.isLineEllipsized(it) }; val button = up(n).firstOrNull { SemanticsActions.OnClick in it.config }?.let { it.config.getOrNull(SemanticsProperties.Role) == Role.Button && it.size.height < 130 } == true
            if (!cut && (t.didOverflowHeight || (0 until t.lineCount).any { t.getLineRight(it) - t.getLineLeft(it) > n.size.width + 3 })) bad += "$w 글자가 칸을 넘음"
            if (cut && button && "에티오피아" !in text(n)!!) bad += "$w 버튼 글자가 …로 줄어듦"
            if (t.lineCount > 2 && t.size.width < t.layoutInput.style.fontSize.value * t.layoutInput.density.fontScale * t.layoutInput.density.density * 2.6) bad += "$w 너무 좁아 ${t.lineCount}줄로 쪼개짐"
        }
        fun over(l: List<SemanticsNode>, what: String, part: Float) { for (i in l.indices) for (j in i + 1 until l.size) {
            val a = l[i]; val b = l[j]; val x = a.boundsInRoot.intersect(b.boundsInRoot); if (x.width <= 8 || x.height <= maxOf(8f, part * minOf(a.size.height, b.size.height))) continue
            if (up(a).any { it.id == b.id } || up(b).any { it.id == a.id }) continue
            if (part > 0 && maxOf(a.size.height, b.size.height) > 1.8 * minOf(a.size.height, b.size.height)) continue   // 원 안의 큰 숫자는 줄 높이만 겹치고 글자는 안 겹침
            bad += "$what 겹침: '${words(a).take(16)}' × '${words(b).take(16)}'"
        } }
        over(tap, "누르는 곳", 0f); over(txt, "글자", .35f)
        if (bad.isNotEmpty() || System.getenv("DEV_ALL") != null) rule.onRoot().captureRoboImage("build/shots/dev_${name}_$dev.png")
    }
    /** 덮는 화면이나 창: 밑에 깔린 것은 빼고 봄 */
    private fun over(open: () -> Unit) { under = all().map { it.id }.toSet(); open(); pass(1.0) }
    private fun shut(close: () -> Unit) { close(); pass(1.0); under = emptySet() }
    private fun panel(name: String, open: () -> Unit, close: () -> Unit) { over(open); if ("label" in name) repeat(3) { Thread.sleep(50); pass(.1) }; page(name); shut(close) }
    private fun menu(n: String) { rule.onAllNodes(hasText(n) and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).let { a -> val l = a.fetchSemanticsNodes(); a[l.indices.maxBy { i -> l[i].boundsInRoot.let { b -> maxOf(b.top / safe.bottom, 1 - b.left / safe.right) } }] }.performClick(); pass(1.0) }
    private fun tap(s: String) { rule.onAllNodes(hasText(s, substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); pass(1.0) }

    // ---------- 돌아보기 ----------
    /** [bars] = 위 · 아래 · 오른쪽 시스템 바 (dp) */
    protected fun walk(q: String, bars: Triple<Int, Int, Int>, font: Float = 1f, /** "table" 접어 세움 · "book" 책처럼 꺾음 */ fold: String = "") {
        dev = q.substringBefore("-port").substringBefore("-land").replace("dp", "").replace("-", "") + "_b${bars.second}r${bars.third}" + (if (font > 1) "_f${(font * 100).toInt()}" else "") + if (fold.isEmpty()) "" else "_$fold"
        rule.mainClock.autoAdvance = false; pass(.5); app.net = FakeNet(); appFont(font); RuntimeEnvironment.setQualifiers("$q-xhdpi"); rule.activityRule.scenario.recreate()
        val v = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val i = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, bars.first * 2, 0, 0)).setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, bars.third * 2, bars.second * 2)).build()
        ViewCompat.setOnApplyWindowInsetsListener(v) { w, _ -> val g = w as android.view.ViewGroup; for (n in 0 until g.childCount) ViewCompat.dispatchApplyWindowInsets(g.getChildAt(n), i); WindowInsetsCompat.CONSUMED }
        ViewCompat.dispatchApplyWindowInsets(v, i); pass(2.0)
        val r = rule.onRoot().fetchSemanticsNode().boundsInRoot; safe = Rect(0f, bars.first * 2f, r.right - bars.third * 2, r.bottom - bars.second * 2)
        if (fold.isNotEmpty()) {
            val x = r.right / 2; val y = r.bottom / 2; bend = if (fold == "table") Rect(0f, y - 1, r.right, y + 1) else Rect(x - 1, 0f, x + 1, r.bottom)
            fold(true); pass(1.0)
        }
        val oops = runCatching { look() }.exceptionOrNull()
        // 원은 어느 화면에서나 같은 자리 (눕힌 폰은 원이 왼쪽을 다 써서 예외)
        if (r.bottom >= 960 || "fill_wait" in dials) dials["scale"]?.let { a -> dials.forEach { (n, b) -> if (kotlin.math.abs(a.left - b.left) > 2 || kotlin.math.abs(a.top - b.top) > 2 || kotlin.math.abs(a.width - b.width) > 2) found.getOrPut(n) { linkedSetOf() } += "원이 저울 탭과 다른 자리: ${b.left / 2},${b.top / 2} ${b.width / 2} (저울 탭 ${a.left / 2},${a.top / 2} ${a.width / 2})" } }
        println("DIAL $dev ${dials.size}곳 ${dials["scale"]}")
        val l = found.filterValues { it.isNotEmpty() }
        println("DEV $dev 화면 $pages · 문제 ${l.values.sumOf { it.size }}"); l.forEach { (n, b) -> b.forEach { println("DEV $dev | $n | $it") } }
        if (oops != null) throw oops
        assertTrue(l.entries.joinToString("\n", "$dev\n") { "${it.key}: ${it.value.joinToString(" / ")}" }, l.isEmpty())
    }

    private fun aiFill(app: PourApp) {
        of<LinkViewModel>(); app.link.home(java.net.InetAddress.getLoopbackAddress()); app.link.turn(true); until("ai") { app.link.state.value.addr != null }
        AiPc(app).run { app.link.watching = true; pair { app.link.answer(true) }; hello(); tool("propose_beans", AI_BEANS); tool("propose_recipe", AI_RECIPE); app.link.watching = false }; until("offers") { of<LinkViewModel>().state.offers.size >= 2 }
    }
    private fun aiKnock(app: PourApp, ai: LinkViewModel) { over { AiPc(app).ask(); until("knock") { ai.state.knock != null } } }

    /** 반쯤 접음 · 다 폄 */
    private fun fold(half: Boolean) = folds.overrideWindowLayoutInfo(androidx.window.testing.layout.TestWindowLayoutInfo(listOf(androidx.window.testing.layout.FoldingFeature(rule.activity,
        state = if (half) androidx.window.layout.FoldingFeature.State.HALF_OPENED else androidx.window.layout.FoldingFeature.State.FLAT,
        orientation = if (bend!!.width > bend!!.height) androidx.window.layout.FoldingFeature.Orientation.HORIZONTAL else androidx.window.layout.FoldingFeature.Orientation.VERTICAL))))

    private fun sub(t: String) = rule.onAllNodes(hasText(t, substring = true) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and hasClickAction() and hasAnyAncestor(hasTestTag("tabs"))).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    /** 다섯 메뉴의 소메뉴를 모두 돌며 제목 · 소메뉴 · 큰 메뉴의 자리와 글자 크기가 저울 탭과 같은지 (DESIGN.md 앱 화면 규칙 1~2) */
    private fun frames(sh: ShelfViewModel, gv: GrindViewModel, cv: CuppingViewModel) {
        class Frame(val title: Rect, val tabs: Rect, val fonts: Set<Float>, val menu: List<Rect>, val menuFonts: Set<Float>)
        var first: Frame? = null; val land = safe.height < 960 && safe.width > safe.height   // 눕힌 폰의 저울만 예외 (규칙 1)
        fun font(n: SemanticsNode): List<Float> { val r = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r); return r.map { it.layoutInput.style.fontSize.value * it.layoutInput.density.fontScale } + n.children.flatMap(::font) }
        fun check(name: String) {
            pass(1.5); page(name); val l = all(); val bad = found.getOrPut(name) { linkedSetOf() }
            val tag = { t: String -> l.filter { it.config.getOrNull(SemanticsProperties.TestTag) == t } }; val a = tag("title"); val b = tag("tabs")
            if (a.size != 1 || b.size != 1) { bad += "제목 ${a.size}개 · 소메뉴 ${b.size}개"; return }
            val five = listOf("저울", "레시피북", "원두/도감", "입자 분석", "커핑").map { m -> l.last { n -> SemanticsProperties.Selected in n.config && SemanticsActions.OnClick in n.config && words(n) == m && up(n).none { it.id == b[0].id } } }
            val f = Frame(full(a[0]), full(b[0]), font(b[0]).toSet(), five.map(::full), five.flatMap(::font).toSet()); val z = first ?: run { if (!(land && name.startsWith("m_scale"))) first = f; f }
            fun off(x: Float, y: Float) = kotlin.math.abs(x - y) > 2
            // 가운데에 맞춘 제목은 가운데가, 왼쪽에 맞춘 제목은 왼쪽이 같아야 함
            if (off(z.title.top, f.title.top) || off(z.title.bottom, f.title.bottom) || off(z.title.left, f.title.left) && off(z.title.center.x, f.title.center.x)) bad += "제목 자리가 다름 ${f.title} (처음 ${z.title})"
            if (off(z.tabs.top, f.tabs.top) || off(z.tabs.left, f.tabs.left) || off(z.tabs.width, f.tabs.width) || off(z.tabs.height, f.tabs.height)) bad += "소메뉴 자리가 다름 ${f.tabs} (처음 ${z.tabs})"
            if (z.fonts != f.fonts || f.fonts.size != 1) bad += "소메뉴 글자 크기가 다름 ${f.fonts} (처음 ${z.fonts})"
            if (z.menu.zip(f.menu).any { (p, q) -> off(p.left, q.left) || off(p.top, q.top) || off(p.width, q.width) || off(p.height, q.height) }) bad += "큰 메뉴 자리가 다름"
            if (z.menuFonts != f.menuFonts || f.menuFonts.size != 1) bad += "큰 메뉴 글자 크기가 다름 ${f.menuFonts}"
        }
        menu("레시피북"); check("m_book"); sub("기록"); check("m_book2"); sub("커뮤니티"); check("m_book3"); sub("레시피")
        menu("원두/도감"); for (n in 0..4) { sh.showPart(n); check("m_bean$n") }; sh.showPart(0)
        menu("입자 분석"); check("m_grind"); sub("기록"); check("m_grind2"); sub("그라인더"); check("m_grind3"); sub("측정"); menu("커핑"); check("m_cup"); sub("기록"); check("m_cup2"); sub("준비"); pass(.5)
        menu("저울"); if (!land) { check("m_scale"); sub("기록"); check("m_scale2"); sub("게임"); check("m_scale3"); sub("에쏘"); check("m_scale4"); sub("저울"); pass(1.0) }
    }

    /** 저울 탭에서 내리기: 푸어를 기다릴 때부터 메뉴가 내려가고 곡선이 통째로 보임. [fills] = 메뉴가 아래에 있는 세로 화면 */
    protected fun brewing(fills: Boolean) {
        val vm = of<ScaleViewModel>(); val rc = of<RecipeViewModel>(); until("ready") { of<ShelfViewModel>().shelf.ready.value && rc.ready }; val lance = rc.book.all.first { it.name == "랜스 더블블룸 · 15g" }
        fun bar() = rule.onAllNodes(hasText("커핑") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        fun step(n: String, full: Boolean) { page(n); val bad = found[n]!!; if (fills && bar() == full) bad += if (full) "메뉴가 안 내려감" else "메뉴가 없음"
            if (full) { val c = all().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "slot" }; if (c == null) bad += "곡선이 없음" else { val f = full(c); val b = c.boundsInRoot; println("SLOT $dev $n 높이 ${f.height / 2}")
                if (f.bottom > safe.bottom + 2 || f.height - b.height > 3) bad += "곡선이 잘림 ${(f.bottom - b.bottom) / 2}dp"; if (fills && f.height < 128) bad += "곡선이 너무 낮음 ${f.height / 2}dp" } } }
        menu("저울"); page("scale"); app.scale.startDemo(); pass(1.0); 
        // 레시피 고르기: 누른 자리에서 커지며 열리고, 고르면 막대가 솟음
        fun snap(n: String) { if (System.getenv("DEV_ALL") != null) rule.onRoot().captureRoboImage("build/shots/dev_${n}_$dev.png") }
        fun open(s: String) = rule.onAllNodes(hasText(s) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        under = all().map { it.id }.toSet(); open("레시피 고르기"); for (i in 1..3) { pass(.1); snap("pick_open$i") }; pass(1.5); page("pick_list"); check(rc.sheet != null); rc.sheet = null; for (i in 1..2) { pass(.1); snap("pick_shut$i") }; pass(1.0); under = emptySet()
        vm.pick(lance); for (i in 1..3) { pass(.1); snap("pick_rise$i") }; pass(.5); step("fill_prep", false); over { open("랜스 더블블룸 · 15g") }; page("pick_now"); shut { rc.sheet = null }
        until("dosed") { vm.ui.weight > 14.9 }; pass(1.0); if (vm.ui.guide!!.phase == com.keendult.pour.test.scale.Phase.PREP) vm.startStop(); 
        for (i in 1..3) { pass(.1); if (System.getenv("DEV_ALL") != null) rule.onRoot().captureRoboImage("build/shots/dev_fill_move${i}_$dev.png") }
        pass(.6); if (!vm.ui.running) step("fill_ready", true); until("run") { vm.ui.running }; pass(4.0); step("fill_pour", true); pass(14.0); step("fill_wait", true)
        until("draw") { vm.ui.guide?.phase == com.keendult.pour.test.scale.Phase.DRAW }; pass(1.0); step("fill_draw", true); vm.reset(); vm.reset(); vm.pick(null); app.scale.disconnect(); pass(1.5); step("fill_back", false)
        app.scale.startDemo(); pass(1.0); vm.startStop(); pass(if (fills) .4 else .8); step("fill_free", true); pass(12.0); step("fill_free2", true); vm.reset(); vm.reset(); app.scale.disconnect(); pass(1.0)
        // 에스프레소: 압력센서가 붙으면 바뀌고, 누르면 메뉴가 내려가고, 끝나면 결과
        sub("에쏘"); pass(1.5); step("shot_find", false); vm.tryShot(); pass(1.5); step("shot_wait", false); over { vm.askShot() }; page("shot_set"); vm.pickMachine("그 밖의 레버"); vm.nameMachine("아주 긴 이름의 에스프레소 머신 모델 투"); pass(.6); page("shot_own"); vm.pickMachine("카페랏 로봇"); pass(.6); shut { vm.shotAsk = false }
        until("shot") { vm.ui.shot!!.running }; pass(2.0); step("shot_soak", true); until("drip") { (vm.ui.shot!!.weight ?: 0.0) > 12 }; step("shot_pull", true)
        until("done") { vm.ui.shot!!.done != null }; pass(1.5); under = emptySet(); val back = all().map { it.id }.toSet(); under = back.filter { n -> all().first { it.id == n }.let { x -> (sequenceOf(x) + up(x)).none { it.config.getOrNull(SemanticsProperties.TestTag) == "shot_end" } } }.toSet(); page("shot_done")
        vm.saveShot(); pass(5.0); under = emptySet(); step("shot_next", false); sub("기록"); pass(1.5); page("shot_records"); if (fills) { rule.onAllNodes(hasText("카페랏 로봇 한 샷", substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); pass(1.5) }; page("shot_detail")
        menu("저울"); sub("저울"); pass(1.0); vm.shots.forEach { vm.deleteShot(it.id) }; pass(5.0); step("shot_back", false)
    }

    protected open fun look() {
        val vm = of<ScaleViewModel>(); val sh = of<ShelfViewModel>(); val rc = of<RecipeViewModel>(); val br = of<BrewViewModel>(); val cv = of<CuppingViewModel>(); val gv = of<GrindViewModel>(); val cm = of<CommunityViewModel>(); val pr = of<PracticeViewModel>()
        until("ready") { sh.shelf.ready.value && rc.ready && cv.now != null && gv.ready }
        // 처음 쓰는 날: 비어 있을 때의 카드와 안내
        val td = of<TodayViewModel>(); runBlocking { app.records.load(); app.records.list.value.forEach { app.records.remove(it.id) } }; sh.shelf.beans.value.forEach { sh.shelf.removeBean(it.id) }; pass(1.0); menu("저울"); pass(7.0); page("first_card")
        panel("first_scale", { td.guide = Guide.SCALE }, { td.guide = null }); menu("레시피북"); pass(7.0); page("first_book"); panel("first_follow", { td.guide = Guide.FOLLOW }, { td.guide = null }); over { td.guide = Guide.FOLLOW; td.power = true }; page("first_power"); shut { td.guide = null; td.power = false }
        val long = "에티오피아 예가체프 게뎁 첼베사 워카 사카로 G1 무산소 내추럴 72시간"; val now = System.currentTimeMillis()
        // 채워 넣기: 긴 이름과 빈 값을 섞음
        var b = Bean("d1", long, roaster = "아주 긴 이름의 로스터리 커피 컴퍼니", notes = "블루베리 · 딸기잼 · 밀크초콜릿 · 라벤더", roast = now - 20 * 86_400_000L, left = 320.5, total = 500.0); repeat(3) { b = b.addPack(18.1, 18.0, "f") }
        sh.shelf.beans.value.forEach { sh.shelf.removeBean(it.id) }; sh.shelf.waters.value.forEach { sh.shelf.removeWater(it.id) }; sh.shelf.put(Bean("d2", "케냐 AA", left = 40.0, total = 200.0)); sh.shelf.put(b)
        fun rec(id: String, name: String, sec: Double, book: Boolean) = recordFrom(JSONObject().put("id", id).put("date", now - sec.toLong() * 1_000_000).put("name", name).put("t", sec).put("w", 300).put("dose", 20).put("endKind", "cup").put("src", "dot").put("score", 88).put("beanName", long).put("beanId", "d1").put("tempC", 93).put("grinder", "코만단테 C40 MK4 레드클릭스").put("setting", "28.5").put("flavors", JSONArray(listOf("자두", "홍차", "복숭아"))).put("memo", "조금 빨리 빠졌다. 다음에는 한 칸 가늘게 갈아 보기.")
            .put("samples", JSONArray((0..100).map { i -> val t = i * sec / 100; JSONArray(listOf(t, minOf(300.0, t * 2))) })).put("steps", JSONArray(listOf(JSONObject().put("name", "1차 푸어").put("target", 150).put("at", 0).put("endW", 150), JSONObject().put("name", "2차 푸어").put("target", 300).put("at", 60).put("endW", 300)))).apply { if (!book) put("via", "scm") })
        val rs = listOf(rec("r1", "테츠 10푸어 · 20g", 187.0, false), rec("r2", "테츠 10푸어 · 20g", 214.0, false), rec("r3", "테츠 10푸어 · 20g", 201.0, true))
        val rnd = java.util.Random(3)
        fun ground(id: String, set: String, um: Double) = JSONObject().put("id", id).put("ts", now - um.toLong() * 1000).put("grinder", "코만단테 C40 MK4").put("setting", set).put("beans", long).put("method", "sheet").put("d", JSONArray().also { a -> repeat(400) { a.put(Math.round(um * Math.exp(.3 * rnd.nextGaussian()))) } })
        runBlocking { app.records.load(); app.records.list.value.forEach { app.records.remove(it.id) }; rs.forEach { app.records.add(it) }; app.backup.edit { listOf("practice", "cmKeys", "cmGrind", "flags").forEach(it::remove); it.put("grindscope", JSONArray(listOf(ground("g1", "24", 730.0), ground("g2", "28", 830.0)))) } }
        until("data") { app.records.list.value.size == 3 && Measured.all.size == 2 }; until("idle") { !cm.busy }; cm.refresh(true); until("week") { !cm.busy }; pass(.5)
        val lance = rc.book.all.first { it.name == "랜스 더블블룸 · 15g" }

        frames(sh, gv, cv)
        menu("저울"); page("scale"); panel("today", { td.show() }, { td.open = false }); panel("today_done", { td.show(); td.pick = 1 }, { td.open = false }); over { rule.onNode(hasContentDescription("설정") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick) }; page("settings"); shut { rule.onNode(hasContentDescription("창 닫기") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick) }; app.scale.startDemo(); pass(1.0); page("scale_demo"); app.scale.disconnect(); pass(.5)
        val fb = of<FeedbackViewModel>(); panel("tell", { fb.open() }, { fb.close() }); panel("tell_scale", { fb.open(FeedbackViewModel.SCALE); fb.text = "닷을 켰는데 목록에 안 나와요"; fb.details = true }, { fb.close() })
        val ai = of<LinkViewModel>(); aiFill(app); over { ai.page = LinkPage.Hub }; page("ai_hub"); ai.page = LinkPage.Home; pass(1.0); page("ai"); aiKnock(app, ai); page("ai_knock"); shut { ai.link.answer(null); ai.page = null }
        panel("ai_box", { ai.page = LinkPage.Box }, { ai.page = null }); app.link.state.value.offers.let { l -> panel("ai_beans", { ai.page = LinkPage.One(l.first { it.kind == "beans" }.id) }, { ai.page = null }); panel("ai_recipe", { ai.page = LinkPage.One(l.first { it.kind == "recipe" }.id) }, { ai.page = null }) }
        app.link.turn(false)
        val fw = (app as QuietApp).wrist; val row: () -> Unit = { rule.onNode(hasContentDescription("설정") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); pass(1.0); rule.onAllNodes(hasText("워치 연결") and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick) }
        over(row); page("watch"); fw.near = true; tap("워치 찾기"); page("watch_found"); tap("Galaxy Watch4"); until("watch") { app.watch.state.value.on == com.keendult.pour.test.watch.On.ON }; pass(1.0); page("watch_on"); fw.off(); pass(1.0); page("watch_off"); shut { app.watch.forget(); rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() } }
        sub("기록"); pass(1.0); page("scale_records"); tap("테츠 10푸어"); page("record")
        val adv = of<AdviceViewModel>(); FakeAi().use { f -> val r = { app.records.list.value.first { it.id == "r1" } }; val all = of<RecipeViewModel>().book.all
            over { adv.open(r()) }; if (adv.page == AdvicePage.Ways) { page("adv_ways"); adv.toPick(); pass(1.0) }; page("adv_pick"); adv.join(com.keendult.pour.test.ailink.AiKind.PC); pass(1.0); page("adv_pc"); adv.addr("127.0.0.1:${f.port}"); adv.check(); until("models") { adv.models.isNotEmpty() }; pass(1.0); page("adv_join"); shut { adv.use() }
            shut { adv.shut() }; panel("adv_ask", { adv.begin() }, { adv.shut() }); f.hold = 9000; over { adv.send(r(), r().base(all), listOf("시험")) }; page("adv_wait"); f.hold = 0; adv.back(); adv.shut(); pass(1.0)
            adv.send(r(), r().base(all), listOf("시험")); until("advice") { adv.page == AdvicePage.Show }; pass(1.0); page("adv_show"); f.say = "물을 천천히 부어 보세요."; adv.send(r(), r().base(all), listOf("시험")); until("raw") { adv.raw != null }; pass(1.0); page("adv_raw")
            f.close(); adv.send(r(), r().base(all), listOf("시험")); until("fail") { adv.fail != null }; pass(1.0); page("adv_fail"); adv.close(); adv.change(); pass(1.0); page("adv_pick2"); adv.join(com.keendult.pour.test.ailink.AiKind.OTHER); pass(1.0); page("adv_key"); shut { adv.close(); adv.forget() } }
        val bd = of<BrewViewModel>().bed; val rec1 = { app.records.list.value.first { it.id == "r1" } }; val png = java.io.File.createTempFile("bed", ".png").also { f -> f.outputStream().use { drawBed(700, 900).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        over { bd.photo(android.net.Uri.fromFile(png), false, rec1()); until("bed") { bd.at == BedDesk.At.FIT } }; page("bed_fit"); tap("이대로 보기"); until("bed look") { bd.at == BedDesk.At.SHOW }; pass(1.5); page("bed_show"); bd.choose(null); pass(.5); page("bed_pick"); bd.choose(com.keendult.pour.test.data.Bed.GAP)
        shut { bd.keep(); until("bed kept") { bd.at == null } }; pass(4.0); page("record_bed"); bd.show(rec1()); until("bed saved") { bd.at == BedDesk.At.SHOW }; bd.drop(); pass(1.0)
        panel("record_label", { sh.sheet = Sheet.RecordLabel("r1", "하리오 V60", com.keendult.pour.test.data.Mm.LONG) }, { sh.sheet = null })
        over { tap("비교") }; page("compare_pick"); rule.onAllNodes(hasText("코만단테", substring = true) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); pass(1.5); page("compare"); shut { rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() } }
        menu("저울"); rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; pass(1.0); rule.onAllNodes(hasText("게임") and hasClickAction()).onFirst().let { if (it.isDisplayed()) it.performSemanticsAction(SemanticsActions.OnClick) }; pass(1.0); page("practice")
        over { app.scale.startDemo(); pr.start(Game.BLIND) }; pass(4.0); page("practice_play"); shut { pr.close(); app.scale.disconnect() }; panel("practice_note", { pr.tasting(app.records.list.value[0]) }, { pr.close() })

        menu("레시피북"); page("recipes"); panel("recipe_pick", { rc.sheet = RecipeSheet.Pick }, { rc.sheet = null }); panel("recipe_form", { rc.sheet = RecipeSheet.Form(lance, true) }, { rc.sheet = null }); panel("recipe_ratio", { rc.sheet = RecipeSheet.Ratio }, { rc.sheet = null }); panel("recipe_drippers", { rc.sheet = RecipeSheet.Drippers }, { rc.sheet = null })
        panel("book", { rc.reading = lance }, { rc.reading = null })
        tap("커뮤니티"); page("community"); panel("community_one", { cm.open(cm.week!!.ranks[0]) }, { cm.close() }); over { cm.register(app.records.list.value[0]) }; page("community_name"); cm.named(); pass(1.0); page("community_up"); shut { cm.close() }
        over { br.start(lance) }; page("brew_guide"); val guide = under; over { br.startAt("") }; page("start_pick"); br.startAt("코만단테 C40"); pass(1.5); page("start_dial"); br.startAt("1Zpresso K-Ultra"); pass(1.5); page("start_two"); shut { br.startOff() }; under = guide; br.grind("코만단테", "24"); pass(.5); val low = under; over { tap("오늘의 목표") }; page("goal_pick"); rule.onNode(hasContentDescription("창 닫기") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); pass(1.0); under = low; br.aim(null); pass(.5); page("goal_none"); br.aim(br.offers[0]); br.grind("코만단테", "24"); br.pickBean("d1", 0); pass(.5); page("brew_guide_set"); var k = 0; while (br.ui == null && k++ < 12) { br.next(); pass(1.0); page("brew_prep$k") }; pass(1.0); page("brew_ready"); shut { br.close() }
        over { app.scale.startDemo(); br.start(lance) }; until("pour") { br.active }; pass(5.0); page("brew_pour"); for (n in 0..500) { if (br.result != null) break; pass(1.0) }; until("done") { br.result != null }; repeat(14) { Thread.sleep(10); pass(.5) }; page("brew_result"); shut { br.close(); app.scale.disconnect() }

        over { app.scale.startDemo(); br.start(rc.book.all.first { it.name == "테츠 10푸어 · 20g" }) }; until("many") { br.active }; pass(9.0); page("goal_many"); shut { br.close(); app.scale.disconnect() }
        over { br.cup = CupStory(2, 5, 71, 88, "목표 무게 맞추기가") }; pass(8.0); page("goal_cup"); shut { br.cup = null }

        val od = sh.order; val net = app.net; app.net = OrderNet(); over { od.show(listOf(cap(1080, 2300), cap(720, 500))) }; od.caps[0].cut(true, .2f); pass(.5); page("order_cut"); od.read(); until("order") { od.at == OrderDesk.At.LIST }; pass(1.0); page("order_list"); app.net = net
        for ((n, k) in listOf("grams" to OrderAsk.Grams(2), "roaster" to OrderAsk.Roaster(0), "roast" to OrderAsk.Roast(0), "level" to OrderAsk.Level(0), "fix" to OrderAsk.Fix(1))) { val keep = under; over { od.ask = k }; page("order_$n"); od.ask = null; pass(1.0); under = keep }
        shut { od.close() }; sh.shelf.put(Bean("nd1", "과테말라 안티구아 SHB 워시드", "언덕 로스터스", left = 400.0, total = 400.0)); sh.shelf.put(Bean("nd2", "에티오피아 시다모 74158", left = 200.0, total = 200.0)); panel("order_dates", { od.ask = OrderAsk.Dates(null) }, { od.ask = null })
        panel("guide_dual", { sh.showGuide(Guide.DUAL) {} }, { sh.closeGuide() }); panel("guide_portion", { sh.showGuide(Guide.PORTION) {} }, { sh.closeGuide() }); panel("guide_print", { sh.showGuide(Guide.PRINT) {} }, { sh.closeGuide() }); panel("guide_cup", { sh.showGuide(Guide.CUP) {} }, { sh.closeGuide() }); panel("guide_list", { sh.guides = true }, { sh.guides = false }); menu("원두/도감"); sh.showPart(0); pass(1.0); page("beans"); sh.goTo = BeanKey("d1"); pass(1.5); page("bean"); panel("bean_form", { sh.form("d1") }, { sh.sheet = null }); panel("bean_new", { sh.form() }, { sh.sheet = null }); sh.goTo = BeanKey("nd1"); pass(1.5); page("bean_nodate"); sh.goTo = BeanKey("d1"); pass(1.5); panel("portion_setup", { sh.choosePortion("d1") }, { sh.sheet = null }); panel("bean_label", { sh.labels("d1", listOf(1, 2, 3)) }, { sh.sheet = null }); panel("bean_label_items", { sh.labels("d1", listOf(1, 2, 3)); sh.sheet = (sh.sheet as Sheet.Label).copy(size = com.keendult.pour.test.data.Mm.LONG); sh.labelPart = 1 }, { sh.sheet = null }); panel("bean_label_own", { sh.labels("d1", listOf(1)); sh.sheet = (sh.sheet as Sheet.Label).copy(size = com.keendult.pour.test.data.Mm(45, 25)) }, { sh.sheet = null }); over { sh.labels("d1", listOf(1)) }; panel("print", { sh.sheet = Sheet.Print(sh.sheet as Sheet.Label) }, { sh.sheet = null })
        over { app.scale.startDemo(); sh.choosePortion("d1"); sh.portionOnScale(sh.sheet as Sheet.Setup) }; pass(3.0); page("portion"); shut { sh.portionClose(); app.scale.disconnect(); sh.sheet = null }
        sh.shelf.edit("d2") { it.copy(roast = now - 12 * 86_400_000L, level = "중", top = 19).addPack(18.0, 18.0, "r").addPack(18.0, 18.0, "r").addPack(18.0, 18.0, "g") }; sh.shelf.edit("d1") { it.addPack(18.0, 18.0, "r").addPack(18.0, 18.0, "r") }; pass(.5)
        // 생두와 로스팅 기록
        until("green") { app.green.ready.value }; app.green.move("", ""); app.green.keep("beans", GreenSample.beans().toString()); app.green.keep("real", GreenSample.real().toString()); app.green.edit("rst2") { put("review", "크랙이 계획대로였어요. 다음에는 갈변을 조금만 늘려 보세요.") }; sh.green.shelve("rst2")
        sh.showPart(4); pass(1.0); page("green"); sh.goTo = GreenKey("1"); pass(1.0); page("green_one"); sh.goTo = RoastKey("rst2"); pass(1.0); page("roast_rec"); sh.goTo = BeanKey("rst2"); pass(1.0); page("bean_own"); panel("green_form", { sh.green.form() }, { sh.green.draft = null })
        sh.showPart(0); pass(1.0); page("beans_own"); sh.shelf.removeBean("rst2"); app.green.keep("beans", "[]"); app.green.keep("real", "{}"); pass(.5)
        sh.showPart(1); pass(1.0); page("packs"); sh.goTo = PackKey("d1", "r"); pass(1.0); page("pack_one"); panel("pack_move", { sh.startMove(sh.shelf.bean("d1")!!, false) }, { sh.sheet = null }); panel("pack_out", { sh.startMove(sh.shelf.bean("d1")!!, true) }, { sh.sheet = null }); panel("pack_setup", { sh.sheet = Sheet.Setup("d2", "r", 18.0, 2) }, { sh.sheet = null }); sh.goTo = null; pass(.5); sh.showPart(2); pass(1.0); page("waters"); panel("water_add", { sh.sheet = Sheet.AddWater }, { sh.sheet = null })

        val dx = of<DexViewModel>(); sh.showPart(3); pass(1.0); page("dex"); panel("dex_one", { dx.at = dx.dex.lands.keys.first() }, { dx.at = null }); panel("dex_next", { dx.at = "태국" }, { dx.at = null }); dx.part = 1; pass(.6); page("dex_way"); dx.part = 2; pass(.6); val cf = of<CafeViewModel>(); page("cafe_none")
        runBlocking { app.backup.edit { it.put("cafes", org.json.JSONArray(CAFES.map { c -> c.json() })) } }; until("cafes") { cf.cafes.size == CAFES.size }; pass(1.0); page("cafe"); panel("cafe_one", { dx.at = "@c1" }, { dx.at = null }); panel("cafe_ask", { cf.open() }, { cf.ask = false })
        panel("cafe_form", { cf.hand(); cf.draft!!.name = "달빛 로스터스 성수 쇼룸" }, { cf.close() }); over { cf.won = Stamped(CAFES[0], true, true, 1, listOf("케냐 AA 200g")) }; pass(4.0); page("scene_stamp"); shut { cf.won = null }; dx.part = 0; pass(.5)
        val roast = RoastCard("https://roaster.example/guji", "", 15.0, 240.0, "93℃", "중간 굵기, C40 24클릭", "V60", 120.0, 180.0, listOf(0.0 to 40.0, 40.0 to 120.0, null to 190.0, 110.0 to 240.0)); val rb = sh.shelf.beans.value.first(); sh.shelf.put(rb.copy(card = roast)); sh.showPart(0); panel("roast_bean", { sh.goTo = BeanKey(rb.id) }, {}); panel("roast_form", { sh.cards.hand(roast) {} }, { sh.cards.close() }); sh.shelf.put(rb); pass(.8)
        over { dx.born = listOf("에티오피아") }; pass(5.0); page("scene_land"); shut { dx.told() }; sh.showPart(0); pass(.5)

        menu("입자 분석"); gv.view = GrindView.MEASURE; pass(1.0); page("grind"); rule.onNode(hasContentDescription("붙은 가루는 빼요", substring = true) and hasContentDescription("번째 장면", substring = true)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); pass(4.5); page("grind_pick"); gv.view = GrindView.RECORDS; pass(1.0); page("grind_records"); panel("grind_compare", { gv.compare = listOf("g1", "g2") }, { gv.leave() }); gv.view = GrindView.MILL; pass(1.0); page("grind_mill"); gv.view = GrindView.MEASURE; pass(.5)

        cv.discard(); cv.set { it.copy(pro = true) }; menu("커핑"); pass(6.0); page("cupping"); panel("cup_sample", { cv.show(CupSheet("smp", 0), null) }, { cv.closeSheet() })
        menu("저울")   // 덮는 화면 밑의 커핑 탭도 같이 바뀌어서 다른 탭에서 엶
        over { cv.start() }; page("cup_dry"); cv.pour(); pass(4.0); page("cup_pour"); cv.peek(CupStage.TASTE); pass(.5); page("cup_taste"); cv.peek(CupStage.COOL); pass(.5); page("cup_cool"); cv.result(); pass(2.0) /* 물 붓기 알림이 다 사라진 뒤 */; page("cup_result"); shut { cv.discard() }
        if (bend != null) { app.scale.startDemo(); br.start(lance); until("fold pour") { br.active }; pass(3.0); bend?.let {
            // 붓는 중에 폈다가 다시 접어도 재던 값이 이어짐
            val t = br.ui!!.seconds; val n = br.ui!!.samples.size; fold(false); pass(1.0); check(br.active && br.ui!!.seconds > t && br.ui!!.samples.size > n) { "펴는 동안 추출이 끊김" }
            fold(true); pass(1.0); check(br.active && br.ui!!.seconds > t + 1) { "접는 동안 추출이 끊김" }
        }; br.close(); app.scale.disconnect(); pass(1.0) }
        val tr = of<TriedViewModel>(); over { vm.result = "r1" }; pass(3.0); page("scene_result"); shut { vm.closeResult() }; over { pr.up = 3 to 74 }; pass(3.0); page("scene_up"); shut { pr.up = null }
        cm.week!!.ranks.let { l -> over { cm.won = Won("랜스 더블블룸 · 15g", 1, 5, l[0], (l + l + l).take(5)); cm.sheet = CmSheet.WON }; pass(.7); page("scene_ranks"); pass(5.5); page("scene_won"); shut { cm.closeSheet() } }
        panel("scene_tried", { tr.page = true }, { tr.page = false }); over { tr.note = Feat.COMPARE }; pass(1.0); under = emptySet(); rule.onRoot().captureRoboImage("build/shots/dev_scene_note_$dev.png"); tr.note = null; pass(.5); over { tr.openCard() }; pass(6.0); page("scene_finish"); shut { tr.closeCard() }
        panel("backup", { of<BackupViewModel>().open = true }, { of<BackupViewModel>().close() })
    }
    protected val GEST = Triple(24, 24, 0); protected val KEYS = Triple(24, 48, 0); protected val DOCK = Triple(24, 56, 0)
}

class DevicePhoneTest : DeviceWalk() {
    @Test fun p360() = walk("w360dp-h740dp-port", KEYS)
    @Test fun p360big() = walk("w360dp-h740dp-port-night", KEYS, 1.3f)
    @Test fun p320() = walk("w320dp-h640dp-port", KEYS)
    @Test fun p412() = walk("w412dp-h915dp-port", GEST)
}
class DeviceFoldTest : DeviceWalk() {
    @Test fun closed() = walk("w345dp-h840dp-port", KEYS)
    @Test fun openPort() = walk("w701dp-h841dp-port", DOCK)
    @Test fun openLand() = walk("w841dp-h701dp-land", DOCK)
    @Test fun phoneLand() = walk("w892dp-h412dp-land", Triple(24, 0, 48))
}
/** 반쯤 접은 자세: 접어 세움(폴드 두 방향 · 플립)과 책처럼 꺾음 */
class DevicePostureTest : DeviceWalk() {
    @Test fun foldTable() = walk("w841dp-h701dp-land", DOCK, fold = "table")
    @Test fun foldBook() = walk("w701dp-h841dp-port", DOCK, fold = "book")
    @Test fun flipTable() = walk("w412dp-h915dp-port", GEST, fold = "table")
    @Test fun foldTableBig() = walk("w841dp-h701dp-land-night", DOCK, 1.3f, "table")
    @Test fun foldBookBig() = walk("w701dp-h841dp-port-night", DOCK, 1.3f, "book")
}
class DeviceTabletTest : DeviceWalk() {
    /** 폰과 폴드 사이의 어중간한 폭: 화면 분할이나 창으로 띄웠을 때 */
    @Test fun w500() = walk("w500dp-h900dp-port", GEST)
    @Test fun w620() = walk("w620dp-h1070dp-port", GEST)
    @Test fun t600() = walk("w600dp-h960dp-port", DOCK)
    @Test fun t960() = walk("w960dp-h600dp-land", DOCK)
    @Test fun t800() = walk("w800dp-h1280dp-port", DOCK)
    /** 사용자 태블릿 K11 (1200 × 1920, 213dpi) */
    @Test fun k11land() = walk("w1442dp-h901dp-land-night", Triple(28, 55, 0))
    @Test fun k11port() = walk("w901dp-h1442dp-port-night", Triple(28, 55, 0))
    @Test fun t1280() = walk("w1280dp-h800dp-land", DOCK)
    @Test fun t1280big() = walk("w1280dp-h800dp-land-night", DOCK, 1.3f)
}

/** 앱 글씨 크기 단계마다 (좁은 폰 · 보통 폰 · 눕힌 폰 · 태블릿) */
class DeviceTextTest : DeviceWalk() {
    @Test fun p360x115() = walk("w360dp-h740dp-port", KEYS, 1.15f)
    @Test fun p360x150() = walk("w360dp-h740dp-port", KEYS, 1.5f)
    @Test fun p320x130() = walk("w320dp-h640dp-port", KEYS, 1.3f)
    @Test fun p320x150() = walk("w320dp-h640dp-port-night", KEYS, 1.5f)
}
class DeviceTextWideTest : DeviceWalk() {
    @Test fun p412x150() = walk("w412dp-h915dp-port", GEST, 1.5f)
    @Test fun landx150() = walk("w892dp-h412dp-land", Triple(24, 0, 48), 1.5f)
    @Test fun t960x150() = walk("w960dp-h600dp-land", DOCK, 1.5f)
    @Test fun t800x150() = walk("w800dp-h1280dp-port", DOCK, 1.5f)
}

/** 저울 탭에서 내릴 때 곡선이 잘리지 않는지: 작은 폰부터 울트라까지, 글씨 크기마다 */
class FillTest : DeviceWalk() {
    override fun look() = brewing(true)
    @Test fun ultra() = walk("w412dp-h892dp-port", KEYS)
    @Test fun p360() = walk("w360dp-h740dp-port", KEYS)
    @Test fun p320() = walk("w320dp-h640dp-port", KEYS)
    @Test fun closedFold() = walk("w345dp-h840dp-port", KEYS)
    @Test fun ultraBig() = walk("w412dp-h892dp-port-night", KEYS, 1.3f)
}
class FillMoreTest : DeviceWalk() {
    override fun look() = brewing(true)
    @Test fun phoneLand() = walk("w892dp-h412dp-land", Triple(24, 0, 48))
    @Test fun p360big() = walk("w360dp-h740dp-port", KEYS, 1.3f)
    @Test fun p360x150() = walk("w360dp-h740dp-port", KEYS, 1.5f)
    @Test fun p320x150() = walk("w320dp-h640dp-port", KEYS, 1.5f)
    @Test fun flipTable() = walk("w412dp-h915dp-port", GEST, fold = "table")
}
class FillWideTest : DeviceWalk() {
    override fun look() = brewing(false)
    @Test fun openPort() = walk("w701dp-h841dp-port", DOCK)
    @Test fun openLand() = walk("w841dp-h701dp-land", DOCK)
    @Test fun foldTable() = walk("w841dp-h701dp-land", DOCK, fold = "table")
    @Test fun k11port() = walk("w901dp-h1442dp-port-night", Triple(28, 55, 0))
    @Test fun k11land() = walk("w1442dp-h901dp-land-night", Triple(28, 55, 0))
}
