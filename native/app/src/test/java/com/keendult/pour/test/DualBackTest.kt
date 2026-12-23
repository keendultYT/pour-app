package com.keendult.pour.test

import com.keendult.pour.test.data.Pour
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.Protocol
import com.keendult.pour.test.scale.ScaleLink
import com.keendult.pour.test.scale.ScaleState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** 듀얼에서 한 대가 없어지면 남은 저울로 한 대 모드 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = QuietApp::class)
class DualBackTest {
    private val app = RuntimeEnvironment.getApplication() as PourApp
    private fun pass(s: Double) = ShadowLooper.idleMainLooper((s * 1000).toLong(), TimeUnit.MILLISECONDS)
    private fun ScaleLink.put(f: String, v: Any) = javaClass.getDeclaredField(f).apply { isAccessible = true }.set(this, v)
    @Suppress("UNCHECKED_CAST") private fun ScaleLink.st() = javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(this) as MutableStateFlow<ScaleState>
    private fun ScaleLink.fake(n: String, mac: String, w: Double) { st().value = ScaleState(Link.ON, n, 80); put("raw", w); put("gotCount", 5); put("target", mac); put("name", n) }
    private fun ScaleLink.lose() { javaClass.getDeclaredMethod("onLost").apply { isAccessible = true }.invoke(this) }
    private fun dual(): ScaleViewModel {
        app.scale.fake("DiFluid", "AA:BB:CC:DD:EE:01", 0.0); app.cup.fake("Bookoo", "AA:BB:CC:DD:EE:02", 12.5)
        return ScaleViewModel(app).also { it.visible = true; pass(.5); assertNotNull("듀얼", it.ui.dual) }
    }
    private fun single(vm: ScaleViewModel, n: String) {
        assertNull("한 대 모드", vm.ui.dual); assertTrue(vm.ui.connected); assertEquals(Link.ON, vm.scale.state.value.link); assertEquals(n, vm.scale.state.value.label); assertEquals(Link.OFF, app.cup.state.value.link)
    }

    @Test fun baseTurnedOff() { val vm = dual(); app.scale.lose(); pass(.5); single(vm, "Bookoo"); assertEquals(12.5, vm.ui.weight, .01) }
    @Test fun baseUnlinked() { val vm = dual(); app.scale.disconnect(); pass(.5); single(vm, "Bookoo"); app.scale.disconnect(); pass(.5); assertEquals(Link.OFF, app.scale.state.value.link); assertNull(vm.ui.dual) }
    @Test fun cupUnlinked() { val vm = dual(); app.cup.disconnect(); pass(.5); single(vm, "DiFluid") }
    @Test fun cupTurnedOff() { val vm = dual(); app.cup.lose(); pass(.5); assertNull(vm.ui.dual); assertEquals("DiFluid", vm.scale.state.value.label) }

    /** 재는 중에는 역할을 바꾸지 않고 끝난 뒤에 */
    @Test fun waitsWhileRunning() {
        val vm = dual(); vm.startStop(); pass(1.0); assertTrue(vm.ui.running); app.scale.disconnect(); pass(1.0)
        assertEquals(Link.OFF, app.scale.state.value.link); assertEquals(Link.ON, app.cup.state.value.link)
        vm.startStop(); pass(.5); single(vm, "Bookoo")
    }

    @Test fun recipeStays() {
        val vm = dual(); val r = Recipe("c1", "시험", "", "", "V60", 15.0, "92℃", "", "", 150.0, 180.0, listOf(Pour("뜸", 45.0, 0.0), Pour("끝", 240.0, 80.0))); vm.pick(r); pass(.5)
        app.scale.lose(); pass(.5); single(vm, "Bookoo"); assertSame(r, vm.recipe); assertEquals(r.name, vm.ui.recipe?.name)
    }

    /** DiFluid 공식 규격의 예와 같은 명령 */
    @Test fun difluidCommands() {
        fun hex(b: ByteArray) = b.joinToString(" ") { "%02X".format(it) }
        assertEquals("DF DF 01 00 01 01 C1", hex(Protocol.difluidCmd(1, 0, 1))); assertEquals("DF DF 03 00 00 C1", hex(Protocol.difluidCmd(3, 0)))
    }

    /** 물어야만 답하는 저울은 초당 10번 묻고, 스스로 보내는 저울에는 묻지 않음 */
    @Test fun asksOnlyWhenNeeded() {
        fun run(own: (Int) -> Int): Pair<Int, Int> { val a = com.keendult.pour.test.scale.Asker(0); var got = 0; var asks = 0; for (i in 0 until 100) { if (a.next(got)) { asks++; got++ }; got += own(i) }; return asks to got }
        assertEquals(100 to 100, run { 0 }); val (a, g) = run { 1 }; assertTrue("$a", a <= 12); assertTrue("$g", g >= 100)
        val (b, h) = run { if (it % 2 == 0) 1 else 0 }; assertEquals(100, b); assertEquals(150, h)
    }
}
