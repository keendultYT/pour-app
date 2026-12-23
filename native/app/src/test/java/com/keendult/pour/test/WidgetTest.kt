package com.keendult.pour.test

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.lifecycle.ViewModelProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.keendult.pour.test.data.Bean
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.bestWay
import com.keendult.pour.test.data.nearDay
import com.keendult.pour.test.data.today0
import com.keendult.pour.test.data.todayBean
import com.keendult.pour.test.widget.BeanBody
import com.keendult.pour.test.widget.ScaleBody
import com.keendult.pour.test.widget.TodayBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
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

/** 홈 화면 위젯 셋과, 위젯에서 앱의 그 자리로 가는 것 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = QuietApp::class, qualifiers = "w412dp-h915dp-port-xhdpi")
class WidgetTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()
    private fun bean(id: String, days: Int?, left: Double = 84.0, name: String = "첼베사 내추럴") = Bean(id, name, level = "중", roast = days?.let { today0() - it * day }, total = 200.0, left = left)
    private fun rec(id: String, bean: String, rating: Int, ago: Int = 1, name: String = "테츠 4:6", more: JSONObject.() -> Unit = {}) =
        Record(id, now - ago * day, name, 185.0, 300.0, 20.0, "dripper", emptyList(), JSONObject().put("src", "dot").put("beanId", bean).put("tempC", 93).put("taste", JSONObject().put("rating", rating)).apply(more).toString())

    @Test fun picks() {
        val good = bean("a", 12); val soon = bean("b", 3); val old = bean("c", 80); val gone = bean("d", 12, 0.0); val ice = bean("e", 12).copy(frozenAt = today0())
        assertEquals("a", todayBean(listOf(old, soon, ice, gone, good))?.id); assertEquals("b", todayBean(listOf(old, soon))?.id); assertEquals(null, todayBean(listOf(gone, ice)))
        assertEquals("조금 남은 것보다 한 잔 되는 것", "a", todayBean(listOf(bean("x", 20, 3.0), good))?.id)
        val l = listOf(rec("1", "a", 0), rec("2", "a", 4, 3), rec("3", "a", 5, 9), rec("4", "a", 5, 5), rec("5", "b", 5), rec("6", "a", 5, 1, "저울 추출"), rec("7", "a", 5, 1) { put("src", "book") }, rec("8", "a", 5, 1) { put("demo", true) })
        assertEquals("평가 높은 것 중 최근", "4", bestWay(good, l)?.id); assertEquals("1", bestWay(good, l.take(1))?.id); assertEquals(null, bestWay(old, l))
        assertEquals("오늘", nearDay(now)); assertEquals("어제", nearDay(today0() - 1)); assertTrue("월" in nearDay(now - 9 * day))
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun draw(name: String, w: Int, h: Int, body: @Composable () -> Unit) = runBlocking {
        val rv = GlanceRemoteViews().compose(RuntimeEnvironment.getApplication(), DpSize(w.dp, h.dp)) { body() }.remoteViews
        val ctx = rule.activity.createConfigurationContext(RuntimeEnvironment.getApplication().resources.configuration)
        val d = 3; val box = FrameLayout(ctx); box.addView(rv.apply(ctx, box))
        val k = ctx.resources.displayMetrics.density
        box.measure(View.MeasureSpec.makeMeasureSpec((w * k).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((h * k).toInt(), View.MeasureSpec.EXACTLY)); box.layout(0, 0, (w * k).toInt(), (h * k).toInt())
        // 글자가 말줄임되거나 카드 밖으로 나가지 않는지 (원두 이름만 말줄임 허용)
        fun walk(v: View, x: Int, y: Int) {
            if (v is TextView && v.text.isNotEmpty()) {
                val at = "$name ${w}x$h '${v.text}'"
                if (!(x >= 0 && y >= 0 && x + v.width <= box.width && y + v.height <= box.height)) bad += "$at 카드 밖"
                if (v.layout.height + v.paddingTop + v.paddingBottom > v.height + 1) bad += "$at 세로로 잘림"
                if ("내추럴" !in v.text && "워시드" !in v.text) { if ((0 until v.layout.lineCount).sumOf { v.layout.getEllipsisCount(it) } > 0) bad += "$at 말줄임" }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) v.getChildAt(i).let { walk(it, x + it.left - v.scrollX, y + it.top - v.scrollY) }
        }
        walk(box, 0, 0)
        val bmp = Bitmap.createBitmap((w * d), (h * d), Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(d / k, d / k); box.draw(c)
        bmp.captureRoboImage("build/shots/w_${name}_${w}x$h.png")
    }

    private val bad = ArrayList<String>()
    @org.junit.After fun nothingCut() = assertEquals(emptyList<String>(), bad)
    private fun all(tag: String) {
        val recs = listOf(rec("4", "a", 5)); val a = listOf(bean("a", 12))
        for ((w, h) in listOf(260 to 84, 180 to 60, 340 to 90, 120 to 110, 80 to 60)) draw("scale$tag", w, h) { ScaleBody(recs[0]) }
        for ((w, h) in listOf(110 to 110, 150 to 170, 184 to 184, 250 to 220)) {
            draw("bean$tag", w, h) { BeanBody(a) }
            draw("beanRest$tag", w, h) { BeanBody(listOf(bean("b", 3))) }
        }
        for ((w, h) in listOf(250 to 110, 320 to 140, 364 to 184, 240 to 110)) draw("today$tag", w, h) { TodayBody(a, recs) }
    }
    @Test fun light() {
        all("")
        draw("scaleNone", 260, 84) { ScaleBody(null) }
        draw("beanOld", 184, 184) { BeanBody(listOf(bean("c", 80, 122.5, "에티오피아 예가체프 첼베사 워시드"))) }; draw("beanNoDate", 184, 184) { BeanBody(listOf(bean("n", null))) }
        draw("beanNone", 150, 150) { BeanBody(emptyList()) }; draw("beanIce", 150, 150) { BeanBody(listOf(bean("e", 9).copy(frozenAt = today0()))) }
        draw("todayNone", 320, 150) { TodayBody(emptyList(), emptyList()) }; draw("todayFirst", 320, 170) { TodayBody(listOf(bean("b", 3)), emptyList()) }
        draw("todayOld", 320, 170) { TodayBody(listOf(bean("c", 80, 122.5, "에티오피아 예가체프 첼베사 워시드 G1")), listOf(rec("z", "c", 0))) }
    }
    @Test @Config(qualifiers = "w412dp-h915dp-port-night-xhdpi") fun dark() = all("Dark")
    @Test @Config(fontScale = 1.3f) fun bigText() = all("Big")

    // ---------- 눌러서 열기 ----------
    private fun <T : androidx.lifecycle.ViewModel> of(c: Class<T>) = ViewModelProvider(rule.activity)[c]
    private fun pass(s: Double) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat((s * 10).toInt()) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) } }
    private fun until(what: String, ok: () -> Boolean) { for (i in 0..900) { if (ok()) return; Thread.sleep(10); pass(.1) }; error(what) }
    private fun tap(g: Go) { rule.runOnUiThread { androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(rule.activity, g.into(Intent(rule.activity, MainActivity::class.java))) }; pass(1.0) }

    @Test fun opensTheRightPlace() {
        rule.mainClock.autoAdvance = false; pass(1.0)
        val sh = of(ShelfViewModel::class.java); val rc = of(RecipeViewModel::class.java); val br = of(BrewViewModel::class.java); val app = br.getApplication<PourApp>()
        until("ready") { rc.ready && sh.shelf.ready.value }
        rule.runOnUiThread { app.scale.startDemo() }; pass(1.0)
        val bk = of(BackupViewModel::class.java); val f = java.io.File.createTempFile("input", ".json").apply { writeText(WidgetTest::class.java.getResource("/web-backup.json")!!.readText()) }
        bk.read(android.net.Uri.fromFile(f)); until("read") { bk.incoming != null }; bk.apply(); until("apply") { !bk.busy && !bk.open && rc.book.all.any { it.name == "내 레시피" } }
        val book = rc.book.all.first { it.name == "내 레시피" }; rule.runOnUiThread { sh.shelf.put(bean("a", 12)) }
        CoroutineScope(Dispatchers.Default).launch { app.records.add(rec("r1", "a", 5, name = book.name)) }; until("rec") { app.records.list.value.any { it.id == "r1" } }
        tap(Go(Go.BEANS, "a")); rule.onRoot().captureRoboImage("build/shots/w_open_bean.png"); assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasText("디개싱 · 마시기 좋은 기간")).fetchSemanticsNodes().isNotEmpty())
        tap(Go(Go.BREW, "r1")); until("brew") { br.open }; assertEquals(book.name, br.recipe?.name); assertEquals("원두도 그대로", "a", br.setup.bean); assertEquals(93.0, br.setup.temp!!, .01); pass(1.0); rule.onRoot().captureRoboImage("build/shots/w_open_brew.png")
        val was = br.recipe; tap(Go(Go.RECIPES)); assertTrue("하던 추출은 그대로", br.open && br.recipe === was); rule.runOnUiThread { br.close() }; pass(.5)
        tap(Go(Go.SCALE)); rule.onRoot().captureRoboImage("build/shots/w_open_scale.png")
    }

    /** 앱이 꺼져 있을 때 눌러도 그 자리로. 화면이 다시 만들어질 때는 되풀이하지 않음 */
    @Test fun opensFromCold() {
        rule.mainClock.autoAdvance = false; pass(1.0)
        val app = of(BrewViewModel::class.java).getApplication<PourApp>()   // 화면이 쓰는 앱 (여러 시험을 이어 돌리면 앞 시험의 앱일 수 있음)
        rule.runOnUiThread { rule.activity.finish() }
        CoroutineScope(Dispatchers.Default).launch { app.shelf.load(); app.shelf.put(bean("cold", 12)); app.shelf.flush() }; until("bean") { app.shelf.bean("cold") != null }
        val sc = androidx.test.core.app.ActivityScenario.launch<MainActivity>(Go(Go.BEANS, "cold").into(Intent(rule.activity, MainActivity::class.java)))
        var sh: ShelfViewModel? = null; sc.onActivity { sh = ViewModelProvider(it)[ShelfViewModel::class.java] }
        val there = { rule.onAllNodes(androidx.compose.ui.test.hasText("디개싱 · 마시기 좋은 기간")).fetchSemanticsNodes().isNotEmpty() }
        until("open") { there() }; assertEquals(null, sh!!.goTo)
        sc.recreate(); pass(1.0); sc.onActivity { a -> val f = MainActivity::class.java.getDeclaredField("go"); f.isAccessible = true; assertEquals(null, (f.get(a) as androidx.compose.runtime.State<*>).value) }
        sc.close()
    }

    /** 위젯마다, 단추마다 다른 곳으로 가는지: 안드로이드에 실제로 건네는 것을 눌러 봄 */
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test fun eachTapGoesItsWay() = runBlocking {
        val recs = listOf(rec("r9", "a", 5)); val got = ArrayList<Go?>()
        for (body in listOf<@Composable () -> Unit>({ ScaleBody(null) }, { BeanBody(listOf(bean("a", 12))) }, { TodayBody(listOf(bean("a", 12)), recs) }, { TodayBody(listOf(bean("b", 12)), recs) })) {
            val box = FrameLayout(rule.activity); box.addView(GlanceRemoteViews().compose(rule.activity, DpSize(320.dp, 170.dp)) { body() }.remoteViews.apply(rule.activity, box))
            fun walk(v: View) {
                if (v.hasOnClickListeners()) { v.performClick(); org.robolectric.Shadows.shadowOf(rule.activity.application as android.app.Application).nextStartedActivity?.let { got += Go.of(it) } }
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(box)
        }
        assertEquals(listOf(Go(Go.SCALE), Go(Go.BEANS, "a"), Go(Go.BEANS, "a"), Go(Go.BREW, "r9"), Go(Go.BEANS, "b"), Go(Go.RECIPES)), got)
    }
}
