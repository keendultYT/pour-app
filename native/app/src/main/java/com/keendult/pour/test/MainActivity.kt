package com.keendult.pour.test

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.ui.BackupPanel
import com.keendult.pour.test.ui.BrewPicks
import com.keendult.pour.test.ui.BrewScreen
import com.keendult.pour.test.ui.RecordActs
import com.keendult.pour.test.ui.Empty
import com.keendult.pour.test.ui.Glyph
import com.keendult.pour.test.ui.Hinge
import com.keendult.pour.test.ui.Ico
import com.keendult.pour.test.ui.PortionActions
import com.keendult.pour.test.ui.PortionScreen
import com.keendult.pour.test.ui.PourTheme
import com.keendult.pour.test.ui.RecipePanels
import com.keendult.pour.test.ui.RecordDetail
import com.keendult.pour.test.ui.RecordList
import com.keendult.pour.test.ui.ResultPanel
import com.keendult.pour.test.ui.ScaleActions
import com.keendult.pour.test.ui.ScalePanel
import com.keendult.pour.test.ui.ScaleScreen
import com.keendult.pour.test.ui.pour
import kotlinx.serialization.Serializable

val BLE_PERMS: Array<String> =
    if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

class MainActivity : ComponentActivity() {
    private val vm by viewModels<ScaleViewModel>()
    private val bk by viewModels<BackupViewModel>()
    private val sh by viewModels<ShelfViewModel>()
    private val rc by viewModels<RecipeViewModel>()
    private val br by viewModels<BrewViewModel>()
    private var opened by mutableIntStateOf(0)   // 위젯에서 열면 저울 화면으로

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { PourTheme { App(vm, bk, sh, rc, br, opened) } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); opened++ }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun App(vm: ScaleViewModel, bk: BackupViewModel, sh: ShelfViewModel, rc: RecipeViewModel, br: BrewViewModel, opened: Int) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var record by rememberSaveable { mutableStateOf<String?>(null) }   // 원두에서 눌러 열 기록
    var picking by rememberSaveable { mutableStateOf(false) }
    val scale by vm.scale.state.collectAsStateWithLifecycle()
    val records by vm.records.list.collectAsStateWithLifecycle()
    val view = LocalView.current
    val ctx = view.context
    val snack = remember { SnackbarHostState() }
    fun allowed() = BLE_PERMS.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

    LaunchedEffect(opened) { if (opened > 0 && !br.open) tab = 0 }
    SideEffect { view.keepScreenOn = scale.link == Link.ON }
    LaunchedEffect(scale.message) { scale.message?.let { snack.currentSnackbarData?.dismiss(); vm.scale.messageShown(); snack.showSnackbar(it) } }

    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (vm.scale.bluetoothOn) { if (picking) vm.scale.startPicking() } else vm.scale.say("블루투스를 켜야 저울을 찾을 수 있어요")
    }
    fun search() { if (vm.scale.bluetoothOn) vm.scale.startPicking() else turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (allowed()) search() else vm.scale.say("저울을 찾으려면 근처 기기 권한이 필요해요 · 폰 설정에서 켤 수 있어요")
    }
    fun openScale() { picking = true; if (scale.link == Link.OFF) { if (allowed()) search() else ask.launch(BLE_PERMS) } }
    LifecycleStartEffect(Unit) {
        vm.visible = true
        if (allowed()) vm.scale.autoConnect()
        onStopOrDispose { vm.visible = false; if (!picking && scale.link == Link.OFF) vm.scale.stopScan() }
    }

    fun brew(r: com.keendult.pour.test.data.Recipe?) { if (vm.pick(r)) { rc.sheet = null; tab = 0 } }
    /** 레시피북에서 내리기: 준비부터 */
    fun cook(r: com.keendult.pour.test.data.Recipe, from: Record? = null) { if (!vm.ui.idle) vm.scale.say("저울 화면의 추출을 먼저 끝내 주세요") else { rc.sheet = null; br.start(r, from) } }
    fun again(r: Record) {
        val b = rc.book.all.find { it.name == r.name } ?: rc.book.ratio.recipe().takeIf { r.name.startsWith("비율 레시피") }
        if (b == null) vm.scale.say("이 레시피를 목록에서 찾지 못했어요") else { val d = r.dose; cook(if (d != null && kotlin.math.abs(d - (r.baseDose ?: d)) >= 1 && kotlin.math.abs(r.poured / d - b.pourWater / b.dose) < .5) (if (b.ratio) rc.book.ratio.recipe(d) else b.of(d)) else b, r) }
    }
    val est = remember(records, rc.book, sh.shelf.beans.collectAsStateWithLifecycle().value) { br.model(rc.book) }
    val acts = RecordActs(records, br::edit, ::again, { est.est(est.of(it), it.id) }, br.flavors)
    fun bean(r: Record) = pickBean(sh, r.beanId) { b, no -> vm.setBean(r.id, b, no) }
    fun water(r: Record) = pickWater(sh, r.waterId, r.beanId) { vm.setWater(r.id, it) }
    val buzzer = LocalHapticFeedback.current
    LaunchedEffect(br.buzz) { if (br.buzz > 0) buzzer.performHapticFeedback(HapticFeedbackType.LongPress) }
    LaunchedEffect(vm.buzz) { if (vm.buzz > 0) buzzer.performHapticFeedback(HapticFeedbackType.LongPress) }

    val info = currentWindowAdaptiveInfoV2()
    val hinge = info.windowPosture.takeIf { it.isTabletop }?.hingeList?.firstOrNull { !it.isVertical }?.bounds?.let { Hinge(it.top, it.bottom) }
    val c = pour
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Shell(tab, { tab = it }) {
            when (tab) { 0 -> ScaleScreen(
                vm.ui, scale, vm::time,
                ScaleActions(
                    vm::startStop, vm::tare, vm::reset, vm::toggleAuto,
                    openScale = ::openScale, recipe = { rc.sheet = RecipeSheet.Pick },
                ), hinge,
            )
            1 -> RecipeTab(rc, records) { cook(it) }
            2 -> ShelfTab(sh, records) { record = it; tab = 3 }
            else -> RecordsTab(records, { bk.open = true }, record, { record = null }, ::bean, ::water, acts) { vm.delete(it) }
            }
        }
        sh.portion?.let { PortionScreen(it, scale, PortionActions(sh::portionRecord, sh::portionZero, sh::portionUndo, sh::portionClose, ::openScale)) }
        if (br.open) {
            val beans by sh.shelf.beans.collectAsStateWithLifecycle(); val waters by sh.shelf.waters.collectAsStateWithLifecycle()
            BrewScreen(br, rc.book, scale, beans, waters, records, BrewPicks(
                { pickBean(sh, br.setup.bean?.let { i -> if (br.setup.pack > 0) "$i#${br.setup.pack}" else i }, br::pickBean) }, { sh.picker = Picker(false, "섞을 원두 고르기", br.setup.mix, none = "섞지 않기") { i, _ -> br.pickMix(i.takeIf { it != br.setup.bean }) } },
                { pickWater(sh, br.setup.water, br.setup.bean) { br.pickWater(it) } }, ::openScale,
            ), hinge) { r -> RecordDetail(r, false, br::close, { br.close(); vm.delete(it) }, ::bean, ::water, acts = acts, fresh = true) }
        }
        ScalePanel(
            picking, scale, vm.scale.known(), { picking = false; vm.scale.stopPicking() },
            { a, n -> picking = false; vm.scale.connect(a, n) }, vm.scale::disconnect, vm.scale::forget, vm.scale::startDemo,
        )
        RecipePanels(rc, ::brew)
        val kept by bk.kept.collectAsStateWithLifecycle()
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(bk::read) }
        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(bk::write) }
        val beans by sh.shelf.beans.collectAsStateWithLifecycle(); val waters by sh.shelf.waters.collectAsStateWithLifecycle()
        BackupPanel(bk.open, bk.busy, records.size, kept.copy(beans = beans.size, waters = waters.size), bk.incoming, bk.keepMine, { bk.keepMine = it }, { pick.launch(arrayOf("*/*")) }, bk::apply, { save.launch(bk.fileName()) }, bk::close)
        val b = vm.useBean?.let { u -> beans.find { it.id == u.first } }
        ResultPanel(
            vm.ui.finished, b, vm.useBean?.second ?: 0, waters.find { it.id == vm.useWater }, waters.isNotEmpty(),
            { pickBean(sh, vm.useBean?.let { (i, no) -> if (no > 0) "$i#$no" else i }) { i, no -> vm.useBean = i?.let { it to no } } },
            { pickWater(sh, vm.useWater, b?.id) { vm.useWater = it } }, vm::save, vm::discard,
        )
        val hap = LocalHapticFeedback.current
        ShelfPanels(sh, { !vm.ui.idle || br.open }) { hap.performHapticFeedback(HapticFeedbackType.LongPress) }
        SnackbarHost(snack, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 56.dp))
    }
}

private fun pickBean(sh: ShelfViewModel, now: String?, f: (String?, Int) -> Unit) { sh.picker = Picker(false, "원두 고르기", now, packs = true, none = "원두 고르지 않기", onPick = f) }
private fun pickWater(sh: ShelfViewModel, now: String?, bean: String?, f: (String?) -> Unit) { sh.picker = Picker(true, "물 고르기", now, none = "물 고르지 않기", forBean = bean) { i, _ -> f(i) } }

/** 메뉴: 폰은 아래, 넓은 화면은 옆 (창 크기에 따라 저절로) */
@Composable
fun Shell(tab: Int, onTab: (Int) -> Unit, content: @Composable () -> Unit) {
    val c = pour
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            listOf("저울" to Ico.scale, "레시피북" to Ico.recipes, "원두/물" to Ico.beans, "기록" to Ico.records).forEachIndexed { i, (l, ic) ->
                item(tab == i, { onTab(i) }, { Glyph(ic, null) }, label = { Text(l) })
            }
        },
        containerColor = c.bg, contentColor = c.txt,
        navigationSuiteColors = NavigationSuiteDefaults.colors(navigationBarContainerColor = c.bg, navigationRailContainerColor = c.bg),
    ) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) { content() }
    }
}

@Serializable internal data object ListKey : NavKey
@Serializable internal data class DetailKey(val id: String) : NavKey

/** 좁으면 목록 → 상세로 넘어가고, 넓으면 나란히 (구글 android/skills 적응형 안내의 목록-상세) */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun RecordsTab(
    records: List<Record>, onBackup: () -> Unit, first: String? = null, onOpened: () -> Unit = {}, onBean: (Record) -> Unit = {}, onWater: (Record) -> Unit = {}, acts: RecordActs = RecordActs(), onDelete: (String) -> Unit,
) {
    val stack = rememberNavBackStack(ListKey)
    LaunchedEffect(first) { if (first != null) { while (stack.size > 1) stack.removeLastOrNull(); stack.add(DetailKey(first)); onOpened() } }
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2()).copy(horizontalPartitionSpacerSize = 0.dp)
    val two = directive.maxHorizontalPartitions > 1
    val open = (stack.lastOrNull() as? DetailKey)?.id
    NavDisplay(
        backStack = stack, onBack = { stack.removeLastOrNull() },
        sceneStrategies = listOf(rememberListDetailSceneStrategy<NavKey>(directive = directive)),
        entryProvider = entryProvider {
            entry<ListKey>(metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { Empty("기록을 고르면 여기에 나와요") })) {
                RecordList(records, if (two) open else null, { id -> if (stack.lastOrNull() is DetailKey) stack.removeLastOrNull(); stack.add(DetailKey(id)) }, onBackup)
            }
            entry<DetailKey>(metadata = ListDetailSceneStrategy.detailPane()) { k ->
                RecordDetail(records.find { it.id == k.id }, !two, { stack.removeLastOrNull() }, { stack.removeLastOrNull(); onDelete(it) }, onBean, onWater, acts = acts)
            }
        },
    )
}
