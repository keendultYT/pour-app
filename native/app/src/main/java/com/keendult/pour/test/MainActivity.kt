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
import com.keendult.pour.test.ui.Empty
import com.keendult.pour.test.ui.Glyph
import com.keendult.pour.test.ui.Hinge
import com.keendult.pour.test.ui.Ico
import com.keendult.pour.test.ui.PourTheme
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
    private var opened by mutableIntStateOf(0)   // 위젯에서 열면 저울 화면으로

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { PourTheme { App(vm, bk, opened) } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); opened++ }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun App(vm: ScaleViewModel, bk: BackupViewModel, opened: Int) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val scale by vm.scale.state.collectAsStateWithLifecycle()
    val records by vm.records.list.collectAsStateWithLifecycle()
    val view = LocalView.current
    val ctx = view.context
    val snack = remember { SnackbarHostState() }
    fun allowed() = BLE_PERMS.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

    LaunchedEffect(opened) { if (opened > 0) tab = 0 }
    SideEffect { view.keepScreenOn = scale.link == Link.ON }
    LaunchedEffect(scale.message) { scale.message?.let { snack.currentSnackbarData?.dismiss(); vm.scale.messageShown(); snack.showSnackbar(it) } }

    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (vm.scale.bluetoothOn) { if (picking) vm.scale.startPicking() } else vm.scale.say("블루투스를 켜야 저울을 찾을 수 있어요")
    }
    fun search() { if (vm.scale.bluetoothOn) vm.scale.startPicking() else turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (allowed()) search() else vm.scale.say("저울을 찾으려면 근처 기기 권한이 필요해요 · 폰 설정에서 켤 수 있어요")
    }
    LifecycleStartEffect(Unit) {
        vm.visible = true
        if (allowed()) vm.scale.autoConnect()
        onStopOrDispose { vm.visible = false; if (!picking && scale.link == Link.OFF) vm.scale.stopScan() }
    }

    val info = currentWindowAdaptiveInfoV2()
    val hinge = info.windowPosture.takeIf { it.isTabletop }?.hingeList?.firstOrNull { !it.isVertical }?.bounds?.let { Hinge(it.top, it.bottom) }
    val c = pour
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Shell(tab, { tab = it }) {
            if (tab == 0) ScaleScreen(
                vm.ui, scale, vm::time,
                ScaleActions(
                    vm::startStop, vm::tare, vm::reset, vm::toggleAuto,
                    openScale = { picking = true; if (scale.link == Link.OFF) { if (allowed()) search() else ask.launch(BLE_PERMS) } },
                ), hinge,
            ) else RecordsTab(records, { bk.open = true }) { vm.delete(it) }
        }
        ScalePanel(
            picking, scale, vm.scale.known(), { picking = false; vm.scale.stopPicking() },
            { a, n -> picking = false; vm.scale.connect(a, n) }, vm.scale::disconnect, vm.scale::forget, vm.scale::startDemo,
        )
        val kept by bk.kept.collectAsStateWithLifecycle()
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(bk::read) }
        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(bk::write) }
        BackupPanel(bk.open, bk.busy, records.size, kept, bk.incoming, { pick.launch(arrayOf("*/*")) }, bk::apply, { save.launch(bk.fileName()) }, bk::close)
        ResultPanel(vm.ui.finished, vm::save, vm::discard)
        SnackbarHost(snack, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 56.dp))
    }
}

/** 메뉴: 폰은 아래, 넓은 화면은 옆 (창 크기에 따라 저절로) */
@Composable
fun Shell(tab: Int, onTab: (Int) -> Unit, content: @Composable () -> Unit) {
    val c = pour
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            listOf("저울" to Ico.scale, "기록" to Ico.records).forEachIndexed { i, (l, ic) ->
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
fun RecordsTab(records: List<Record>, onBackup: () -> Unit, onDelete: (String) -> Unit) {
    val stack = rememberNavBackStack(ListKey)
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
                RecordDetail(records.find { it.id == k.id }, !two, { stack.removeLastOrNull() }, { stack.removeLastOrNull(); onDelete(it) })
            }
        },
    )
}
