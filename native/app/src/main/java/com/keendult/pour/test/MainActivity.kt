package com.keendult.pour.test

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import com.keendult.pour.test.ui.hingeOf
import com.keendult.pour.test.ui.StageEdge
import com.keendult.pour.test.ui.LocalHinge
import com.keendult.pour.test.ui.LocalStageEdge
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.keendult.pour.test.ui.paneDirective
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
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
import com.keendult.pour.test.data.Kept
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.ui.First
import com.keendult.pour.test.ui.FirstScale
import com.keendult.pour.test.ui.HelloActs
import com.keendult.pour.test.ui.HelloScreen
import com.keendult.pour.test.ui.ResumePanel
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.data.shared
import com.keendult.pour.test.ui.BackupPanel
import com.keendult.pour.test.ui.CmActs
import com.keendult.pour.test.ui.CommunityPanels
import com.keendult.pour.test.ui.CommunityScreens
import com.keendult.pour.test.ui.CommunityTab
import com.keendult.pour.test.ui.MillOthers
import com.keendult.pour.test.ui.PracticePanels
import com.keendult.pour.test.ui.PracticeScreens
import com.keendult.pour.test.ui.PracticeTab
import com.keendult.pour.test.ui.BookBar
import com.keendult.pour.test.ui.BookScreen
import com.keendult.pour.test.ui.GrindActs
import com.keendult.pour.test.ui.GrindPanels
import com.keendult.pour.test.ui.GrindScreen
import com.keendult.pour.test.ui.GrindTab
import com.keendult.pour.test.ui.BrewPicks
import com.keendult.pour.test.ui.BottomPanel
import com.keendult.pour.test.ui.BrewScreen
import com.keendult.pour.test.ui.CupActs
import com.keendult.pour.test.ui.CupCheck
import com.keendult.pour.test.ui.CuppingPanels
import com.keendult.pour.test.ui.CuppingScreen
import com.keendult.pour.test.ui.CuppingTab
import com.keendult.pour.test.ui.CuppingActs
import com.keendult.pour.test.ui.LocalEst
import com.keendult.pour.test.ui.PickMore
import com.keendult.pour.test.ui.ScaleBar
import com.keendult.pour.test.ui.RecordActs
import com.keendult.pour.test.ui.Empty
import com.keendult.pour.test.ui.Glyph
import com.keendult.pour.test.ui.Hinge
import com.keendult.pour.test.ui.Ico
import com.keendult.pour.test.ui.PortionActions
import com.keendult.pour.test.ui.PortionScreen
import com.keendult.pour.test.ui.RecipePanels
import com.keendult.pour.test.ui.RecordDetail
import com.keendult.pour.test.ui.RecordList
import com.keendult.pour.test.ui.ResultPanel
import com.keendult.pour.test.ui.ScaleActions
import com.keendult.pour.test.ui.ScalePanel
import com.keendult.pour.test.ui.ScaleScreen
import com.keendult.pour.test.ui.word
import com.keendult.pour.test.ui.NO_ALBUM
import com.keendult.pour.test.ui.NO_FILES
import com.keendult.pour.test.ui.open
import com.keendult.pour.test.ui.pour
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

val BLE_PERMS: Array<String> =
    if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

/** 홈 화면 위젯에서 앱의 어디로 갈지 */
data class Go(val at: String, val id: String = "") {
    fun into(i: Intent): Intent = i.putExtra("go", at).putExtra("goId", id)
    companion object {
        const val SCALE = "scale"; const val BEANS = "beans"; const val RECIPES = "recipes"; const val BREW = "brew"
        /** 직접 볶은 원두를 나란히 커핑 */ const val CUP = "cup"
        fun of(i: Intent) = i.getStringExtra("go")?.let { Go(it, i.getStringExtra("goId").orEmpty()) }
    }
}

class MainActivity : ComponentActivity() {
    private val go = mutableStateOf<Go?>(null)
    private val vm by viewModels<ScaleViewModel>()
    private val bk by viewModels<BackupViewModel>()
    private val sh by viewModels<ShelfViewModel>()
    private val rc by viewModels<RecipeViewModel>()
    private val br by viewModels<BrewViewModel>()
    private val cv by viewModels<CuppingViewModel>()
    private val gv by viewModels<GrindViewModel>()
    private val cm by viewModels<CommunityViewModel>()
    private val pr by viewModels<PracticeViewModel>()
    private val fb by viewModels<FeedbackViewModel>()
    private val ai by viewModels<LinkViewModel>()
    private val adv by viewModels<AdviceViewModel>()
    private var opened by mutableIntStateOf(0)   // 위젯에서 열면 저울 화면으로

    /** 폰의 글자 크기 · 글씨 굵게 대신 앱에서 고른 것으로 */
    override fun attachBaseContext(base: android.content.Context) { Looks.load(base); super.attachBaseContext(base); applyOverrideConfiguration(Looks.mine()) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 위젯에서 연 것. 화면을 돌리거나 최근 앱에서 다시 열었을 때는 되풀이하지 않음
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) go.value = Go.of(intent)
        // 앱을 새로 열었을 때만 로고가 잠깐 나옴. 위젯과 알림에서 바로 가거나 내리는 중에는 안 나옴
        val fresh = (application as PourApp).opens && savedInstanceState == null && go.value == null && !intent.getBooleanExtra(com.keendult.pour.test.data.WinnerAlert.WON, false) && !vm.ui.running && !br.active
        setContent { Own { App(vm, bk, sh, rc, br, cv, gv, cm, pr, fb, ai, adv, opened, go); var intro by remember { mutableStateOf(fresh) }; if (intro) com.keendult.pour.test.ui.Opening { intro = false } } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); if (intent.getBooleanExtra(com.keendult.pour.test.data.WinnerAlert.WON, false)) cm.refresh(true) else Go.of(intent)?.let { go.value = it } ?: opened++ }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun App(vm: ScaleViewModel, bk: BackupViewModel, sh: ShelfViewModel, rc: RecipeViewModel, br: BrewViewModel, cv: CuppingViewModel, gv: GrindViewModel, cm: CommunityViewModel, pr: PracticeViewModel, fb: FeedbackViewModel, ai: LinkViewModel, adv: AdviceViewModel, opened: Int, go: androidx.compose.runtime.MutableState<Go?> = remember { mutableStateOf(null) }) {
    var settings by rememberSaveable { mutableStateOf(false) }
    var wrist by rememberSaveable { mutableStateOf(false) }   // 워치 연결 화면
    var tab by rememberSaveable { mutableIntStateOf(if (vm.bookFirst) 1 else 0) }
    var part by rememberSaveable { mutableIntStateOf(0) }              // 저울 · 기록 · 게임 · 에쏘
    var essoLast by rememberSaveable { mutableStateOf(false) }         // 에쏘에서 기록으로 넘어가면 에스프레소 기록부터
    // 누른 그 자리에서 에쏘 준비까지 끝냄: 한 박자 늦으면 저울 화면의 카드가 잠깐 떴다 사라짐
    fun toPart(p: Int) { if (p == 1) essoLast = part == 3; part = p; vm.esso(tab == 0 && p == 3) }
    fun toTab(i: Int) { tab = i; vm.esso(i == 0 && part == 3) }
    LaunchedEffect(tab, part) { vm.esso(tab == 0 && part == 3) }
    var bookPart by rememberSaveable { mutableIntStateOf(0) }          // 레시피 · 기록 · 커뮤니티
    var forCup by rememberSaveable { mutableStateOf(false) }           // 컵 저울을 고르는 중
    var record by rememberSaveable { mutableStateOf<String?>(null) }   // 원두에서 눌러 열 기록
    var picking by rememberSaveable { mutableStateOf(false) }
    val low by vm.scale.state.collectAsStateWithLifecycle(); val mug by vm.scale.other!!.state.collectAsStateWithLifecycle()
    val press by (LocalView.current.context.applicationContext as PourApp).gauge.state.collectAsStateWithLifecycle()   // 압력센서
    val scale = low.copy(mug = mug); val cup = vm.scale.other!!
    val records by vm.records.list.collectAsStateWithLifecycle()
    val view = LocalView.current
    val ctx = view.context
    val snack = remember { SnackbarHostState() }
    fun allowed() = BLE_PERMS.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

    // 처음 연 사람에게만: 어떻게 내리는지 묻고, 저울이면 연결까지 (기록이나 저울이 이미 있으면 안 나옴)
    val app = ctx.applicationContext as PourApp; val prefs = remember { ctx.getSharedPreferences("scale", 0) }
    var first by rememberSaveable { mutableStateOf(if (app.greets && !prefs.getBoolean("greeted", false)) First.WAIT else First.OFF) }
    var refused by rememberSaveable { mutableStateOf(false) }; var may by remember { mutableStateOf(allowed()) }; var blue by remember { mutableStateOf(vm.scale.bluetoothOn) }
    fun greeted() { first = First.OFF; prefs.edit().putBoolean("greeted", true).putBoolean("asked", true).apply() }
    LaunchedEffect(first, records.isEmpty()) {
        if (first == First.OFF) return@LaunchedEffect
        vm.records.load()
        if (vm.records.list.value.isNotEmpty() || vm.scale.known().isNotEmpty() && first == First.WAIT) greeted() else if (first == First.WAIT) first = First.HELLO
    }
    val watch by app.watch.state.collectAsStateWithLifecycle()
    // 앱이 꺼지기 전에 내리던 것이 있으면 이어 갈지 물음
    var left by remember { mutableStateOf<Kept?>(null) }
    LaunchedEffect(Unit) {
        if (app.running.on || br.open || !vm.ui.idle) return@LaunchedEffect
        val k = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.running.read() } ?: return@LaunchedEffect
        vm.records.load(); if (br.open || !vm.ui.idle) return@LaunchedEffect
        app.holding = true; left = k; app.trail.add("내리던 추출이 있음 · ${k.kind}")
    }

    // 앱 사용 로그: 연 화면과 추출 시작·끝만. 원두·닉네임·기록 내용은 적지 않음
    val trail = remember { (ctx.applicationContext as PourApp).trail }
    val here = when {
        wrist -> "워치 연결"
        ai.page != null -> "AI 연결"
        adv.page != null || adv.asking -> "AI 조언"
        br.open -> if (br.active) "레시피 추출 · 붓기" else if (br.result != null) "레시피 추출 · 결과" else "레시피 추출 · 준비"
        cv.open -> "커핑 중"; pr.open -> "연습 중"; sh.portion != null -> "소분 저울"; cm.step != null -> "커뮤니티 창"; rc.reading != null -> "책 보기"; gv.full -> "입자 분석 결과"
        tab == 0 -> listOf("저울", "저울 · 기록", "저울 · 게임", "저울 · 에쏘")[part.coerceIn(0, 3)]
        tab == 1 -> listOf("레시피북", "레시피북 · 기록", "레시피북 · 커뮤니티")[bookPart.coerceIn(0, 2)]
        else -> listOf("원두/도감", "입자 분석", "커핑")[(tab - 2).coerceIn(0, 2)]
    }
    LaunchedEffect(here) { trail.add("화면 · $here") }
    val still = vm.ui.idle; val fresh = remember { booleanArrayOf(true) }
    LaunchedEffect(still) { if (fresh[0]) fresh[0] = false else trail.add(if (still) "저울 추출 끝" else "저울 추출 시작") }
    if (sh.sheet is Sheet.Print) { val at = sh.desk.at; LaunchedEffect(at) { trail.add("프린터 · ${sh.desk.printer?.model?.name ?: "고르기"} · $at") } }

    LaunchedEffect(opened) { if (opened > 0 && !br.open && !cv.open && !gv.full && !pr.open && cm.step == null) tab = 0 }
    SideEffect { view.keepScreenOn = scale.link == Link.ON || press.link == Link.ON || rc.reading != null || cv.open || pr.open || ai.awake || adv.waiting || adv.page == com.keendult.pour.test.AdvicePage.Ways }
    SideEffect { ai.waited = adv.page == com.keendult.pour.test.AdvicePage.Ways }
    // 읽었다고 표시하면 scale.message가 비면서 이 효과가 끊기므로, 띄우는 일은 따로 돌림
    val notices = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(scale.message) { scale.message?.let { m -> snack.currentSnackbarData?.dismiss(); vm.scale.messageShown(); notices.launch { snack.showSnackbar(m) } } }

    // 더 닫을 것이 없을 때의 뒤로가기: 한 번 알리고, 바로 한 번 더 누르면 나감. 다른 BackHandler보다 먼저 등록해야 맨 나중 차례가 됨 (아래로 옮기지 말 것)
    var leaving by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(!leaving) { leaving = true; vm.scale.say(if (vm.ui.idle) LEAVE else "추출 중이에요 · $LEAVE") }
    LaunchedEffect(ai.page, ai.state.knock?.id) { if (ai.page != null) snack.currentSnackbarData?.dismiss() }   // 연결 번호를 알림이 가리지 않게
    LaunchedEffect(leaving) { if (leaving) { kotlinx.coroutines.delay(2500); leaving = false; snack.currentSnackbarData?.let { if (it.visuals.message.endsWith(LEAVE)) it.dismiss() } } }

    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (vm.scale.bluetoothOn) { if (picking) (if (forCup) cup else vm.scale).startPicking() } else vm.scale.say("블루투스를 켜야 저울을 찾을 수 있어요")
    }
    /** 드물게 켜기 창이 없는 기기가 있음 */
    fun askBlue() = try { turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: android.content.ActivityNotFoundException) { vm.scale.say("폰 설정에서 블루투스를 켜 주세요") }
    /** 안드로이드 11까지: 폰의 위치를 켜는 화면 */
    fun openPlace() = try { ctx.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: android.content.ActivityNotFoundException) { vm.scale.say("폰 설정에서 위치를 켜 주세요") }
    fun search() { if (vm.scale.bluetoothOn) (if (forCup) cup else vm.scale).startPicking() else askBlue() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        may = allowed(); refused = !may
        if (allowed() && !picking) vm.scale.wake() else if (allowed()) search() else if (picking) vm.scale.say("저울을 찾으려면 근처 기기 권한이 필요해요 · 폰 설정에서 켤 수 있어요")
    }
    fun addCup() { if (scale.demo) { cup.startDemo(); return }; forCup = true; picking = true; if (allowed()) search() else ask.launch(BLE_PERMS) }
    fun openScale() { forCup = false; picking = true; if (scale.link == Link.OFF) { if (allowed()) search() else ask.launch(BLE_PERMS) } }
    LifecycleStartEffect(Unit) {
        vm.visible = true; fb.visible(true); ai.visible(true); app.watch.visible(true)
        vm.scale.active = true
        may = allowed(); blue = vm.scale.bluetoothOn
        if (allowed()) vm.scale.wake()
        else if (first == First.OFF) ctx.getSharedPreferences("scale", 0).let { p -> if (!p.getBoolean("asked", false)) { p.edit().putBoolean("asked", true).apply(); ask.launch(BLE_PERMS) } } // 처음 한 번만 물음
        onStopOrDispose { vm.visible = false; fb.visible(false); ai.visible(false); app.watch.visible(false); vm.scale.rest(); trail.add("앱이 화면에서 내려감"); kotlin.concurrent.thread { trail.save() } }
    }

    // 첫 연결 화면을 보는 동안 블루투스를 켜거나 권한을 주면 바로 찾음
    LaunchedEffect(first) { while (first == First.SCALE) { val a = may && blue; may = allowed(); blue = vm.scale.bluetoothOn; if (may && blue && !a) vm.scale.wake(); kotlinx.coroutines.delay(400) } }
    // 내리는 동안의 알림 권한: 저울을 붙여 준비를 시작할 때 한 번만 물음 (붓는 중에는 안 물음)
    val note = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val ready = br.open && !br.active && br.result == null && scale.link == Link.ON && !scale.demo
    LaunchedEffect(ready) { if (ready && Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("noteAsked", false) && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) { prefs.edit().putBoolean("noteAsked", true).apply(); note.launch(Manifest.permission.POST_NOTIFICATIONS) } }

    fun brew(r: com.keendult.pour.test.data.Recipe?) { if (vm.pick(r, r?.let(rc.book::band))) { rc.sheet = null; tab = 0; part = 0 } }
    /** 레시피북에서 내리기: 준비부터 */
    fun cook(r: com.keendult.pour.test.data.Recipe, from: Record? = null) { if (!vm.ui.idle) vm.scale.say("저울 화면의 추출을 먼저 끝내 주세요") else { rc.sheet = null; br.start(r, from, rc.book.band(r)) } }
    fun again(r: Record) {
        val b = rc.book.all.find { it.name == r.name } ?: rc.book.ratio.recipe().takeIf { r.name.startsWith("비율 레시피") }
        val own = sh.shelf.bean(r.beanId)?.let { x -> x.card?.recipe(x) }?.takeIf { it.name == r.name }
        if (b == null && own != null) cook(r.dose?.takeIf { kotlin.math.abs(it - own.dose) >= 1 && kotlin.math.abs(r.poured / it - own.pourWater / own.dose) < .5 }?.let(own::of) ?: own, r)
        else if (b == null) vm.scale.say("이 레시피를 목록에서 찾지 못했어요") else { val d = r.dose; cook(if (d != null && kotlin.math.abs(d - (r.baseDose ?: d)) >= 1 && kotlin.math.abs(r.poured / d - b.pourWater / b.dose) < .5) (if (b.ratio) rc.book.ratio.recipe(d) else b.of(d)) else b, r) }
    }
    // 홈 화면 위젯에서 누른 곳으로. 하던 것이 있으면 그대로 두고 알림
    LaunchedEffect(go.value, rc.ready) {
        val g = go.value ?: return@LaunchedEffect
        if (g.at == Go.BREW && !rc.ready) return@LaunchedEffect
        vm.records.load(); sh.shelf.load(); go.value = null; if (first != First.OFF) first = First.OFF
        if (left != null) return@LaunchedEffect
        trail.add("위젯에서 열기")
        if (br.open || cv.open || gv.full || pr.open || cm.step != null || sh.portion != null || !vm.ui.idle) { if (g.at != Go.SCALE) vm.scale.say("하던 것을 끝내고 다시 눌러 주세요"); return@LaunchedEffect }
        rc.sheet = null; rc.reading = null; settings = false; sh.sheet = null; ai.page = null; adv.close(); wrist = false; vm.closeResult()
        when (g.at) {
            Go.BEANS -> { tab = 2; sh.showPart(0); sh.shelf.bean(g.id)?.let { sh.goTo = BeanKey(it.id) } }
            Go.RECIPES -> { tab = 1; bookPart = 0 }
            Go.CUP -> { tab = 4; androidx.compose.runtime.snapshotFlow { cv.now }.first { it != null }; if (!cv.line(g.id.split(','))) vm.scale.say("하던 커핑을 끝내고 다시 눌러 주세요") }
            Go.BREW -> { tab = 1; bookPart = 0; vm.records.list.value.find { it.id == g.id }?.let(::again) }
            else -> { tab = 0; part = 0 }
        }
    }
    val est = remember(records, rc.book, sh.shelf.beans.collectAsStateWithLifecycle().value) { br.model(rc.book) }
    fun share(r: Record) { if (r.shared != null) cm.openMine(r) else cm.register(r) }
    // 두 추출 비교: 연 기록과 고른 기록
    var cmpA by rememberSaveable { mutableStateOf<String?>(null) }; var cmpB by rememberSaveable { mutableStateOf<String?>(null) }; var cmpPick by rememberSaveable { mutableStateOf(false) }
    fun compare(r: Record) { if (records.none { it.id != r.id }) vm.scale.say("비교할 다른 기록이 아직 없어요") else { cmpA = r.id; cmpB = null; cmpPick = true } }
    fun label(r: Record) { sh.recordLabel(r.id, rc.book.all.find { it.name == r.name }?.dripperText.orEmpty()) }
    // 라벨 QR을 넣으려고 공유하러 갔다 오면 라벨 창으로 돌아옴
    var qrFor by remember { mutableStateOf<Pair<Sheet.RecordLabel, Int>?>(null) }
    LaunchedEffect(qrFor, cm.step == null) { val q = qrFor; if (q != null && cm.step == null) { if (cm.onList == q.second) sh.sheet = q.first.copy(qr = true); qrFor = null } }
    val acts = RecordActs(records, br::edit, ::again, { est.est(est.of(it), it.id) }, br.flavors, share = ::share, label = ::label, compare = ::compare, advise = adv::open, adviser = adv.who, helper = ai.pals, bed = br.bed, say = vm.scale::say, growth = pr::growth, goal = br::ending)
    fun bean(r: Record) = pickBean(sh, r.beanId) { b, no -> vm.setBean(r.id, b, no) }
    fun water(r: Record) = pickWater(sh, r.waterId, r.beanId) { vm.setWater(r.id, it) }
    val buzzer = LocalHapticFeedback.current
    LaunchedEffect(br.buzz) { if (br.buzz > 0) buzzer.performHapticFeedback(HapticFeedbackType.LongPress) }
    LaunchedEffect(br.alarm, vm.alarm) { if (br.alarm + vm.alarm > 0) repeat(6) { buzzer.performHapticFeedback(HapticFeedbackType.LongPress); kotlinx.coroutines.delay(90) } }
    LaunchedEffect(vm.buzz) { if (vm.buzz > 0) buzzer.performHapticFeedback(HapticFeedbackType.LongPress) }

    LaunchedEffect(pr.buzz) { if (pr.buzz > 0) buzzer.performHapticFeedback(HapticFeedbackType.LongPress) }
    // 켤 때 이번 주 챌린지와 지난주 결과를 받아 둠. 못 받아도 조용히
    LaunchedEffect(Unit) { cm.refresh() }
    LaunchedEffect(cm.onList) { if (cm.onList > 0) { if (br.open) br.close(); vm.closeResult(); tab = 1; bookPart = 2 } }
    val hot = cm.week?.takeIf { it.to > System.currentTimeMillis() }?.recipe?.let { n -> rc.book.all.find { it.name == n } }
    fun fromBook(r: com.keendult.pour.test.data.Recipe) { val off = scale.link == Link.OFF; cook(r); if (off && br.open) openScale() }
    /** 그 원두의 로스터리 권장 레시피로 내리기. 원두도 넣어 둠 */
    fun roast(b: com.keendult.pour.test.data.Bean) { val r = b.card?.recipe(b) ?: return; val no = if (br.open && br.setup.bean == b.id) br.setup.pack else 0; if (vm.ui.idle) br.later = b.id; fromBook(r); if (no > 0) br.pickBean(b.id, no) }
    LaunchedEffect(cv.buzz) { if (cv.buzz > 0) buzzer.performHapticFeedback(HapticFeedbackType.LongPress) }
    val cupActs = CuppingActs(::openScale, { if (!vm.ui.idle) vm.scale.say("저울 화면의 추출을 먼저 끝내 주세요") else if (scale.demo || cv.saved.isNotEmpty()) cv.start() else sh.learn(Guide.CUP, cv::start) }, { sh.showGuide(Guide.CUP) }) { i -> cv.now?.samples?.getOrNull(i)?.let { x -> sh.picker = Picker(false, "${com.keendult.pour.test.data.CUP_L[i]} 원두 고르기", x.beanId, none = "고르지 않기") { id, _ -> cv.bean(i, id) } } }

    // 처음 쓰는 날의 안내와 오늘의 한 장
    val td: TodayViewModel = androidx.lifecycle.viewmodel.compose.viewModel(); val shelfNow by sh.shelf.beans.collectAsStateWithLifecycle(); val shelfOk by sh.shelf.ready.collectAsStateWithLifecycle()
    LifecycleStartEffect(Unit) { td.look(); onStopOrDispose { } }
    var recOk by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { vm.records.load(); recOk = true; sh.shelf.load(); sh.green.green.load(); kotlinx.coroutines.delay(2500); com.keendult.pour.test.roasting.GreenMove.run(sh.getApplication()) }
    val nextUp = remember(records, rc.book) { com.keendult.pour.test.data.nextGoal(records, rc.book.all) }
    fun toBook() { td.open = false; tab = 1; bookPart = 0 }
    fun newBean() { td.open = false; tab = 2; sh.showPart(0); sh.form() }
    val card = if (!shelfOk || !recOk) null else com.keendult.pour.test.ui.face(td, records, shelfNow, nextUp?.takeIf { it.aim.name == br.wish }?.title, { td.guide = Guide.SCALE }, ::toBook, ::newBean)

    // 소리, 레벨업, 해본 것
    com.keendult.pour.test.ui.BrewSounds(if (br.open) br.ui else vm.ui)
    val tr: TriedViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val all by bk.kept.collectAsStateWithLifecycle(); val shelfBeans by sh.shelf.beans.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { pr.settle() }
    LaunchedEffect(bk.appliedAt) { if (bk.appliedAt > 0) pr.settle(true) }
    LaunchedEffect(records, shelfBeans, rc.ready, rc.book.all.size, all.grinds, all.cuppings) {
        if (!rc.ready) return@LaunchedEffect
        vm.records.load(); sh.shelf.load(); app.backup.load(); val k = app.backup.kept.value
        tr.see(com.keendult.pour.test.data.Feat.from(vm.records.list.value, sh.shelf.beans.value, rc.book.all.any { it.own }, k.grinds > 0, k.cuppings > 0), System.currentTimeMillis() - bk.appliedAt < 5000)
    }
    LaunchedEffect(cmpB != null, bookPart == 2 && tab == 1, pr.revealed) {
        val f = buildSet { if (cmpB != null) add(com.keendult.pour.test.data.Feat.COMPARE); if (tab == 1 && bookPart == 2) add(com.keendult.pour.test.data.Feat.PEOPLE); if (pr.revealed > 0) add(com.keendult.pour.test.data.Feat.NOTES) }
        if (f.isNotEmpty() && rc.ready) tr.see(f)
    }
    // 원두 도감: 기록이나 원두가 바뀌면 다시 셈
    val dx: DexViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    LaunchedEffect(records, shelfBeans, recOk, shelfOk) { if (recOk && shelfOk) dx.see(vm.records.list.value, sh.shelf.beans.value, System.currentTimeMillis() - bk.appliedAt < 5000) }
    val cf: CafeViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val shown = br.result ?: vm.result
    LaunchedEffect(shown) { if (shown != null) { kotlinx.coroutines.delay(3000); pr.climb() } }
    // 열 알을 모은 한 잔: 레벨업이 있으면 그다음에
    var cupOn by remember { mutableStateOf(false) }
    LaunchedEffect(br.cup != null, pr.up != null, shown) { if (br.cup == null) cupOn = false else if (pr.up == null) { kotlinx.coroutines.delay(3600); cupOn = !br.open || br.result != null } }
    /** 하는 중에는 아무것도 띄우지 않음 */
    val busy = br.open && br.result == null || !vm.ui.idle || vm.ui.shot?.done != null || vm.shotAsk || cv.open || pr.busy || sh.portion != null || gv.full || cm.step != null || rc.reading != null || left != null || first != First.OFF || sh.sheet != null || sh.picker != null || rc.sheet != null || settings || picking || td.open || td.guide != null || bk.open || pr.up != null || br.cup != null || cm.won != null || tr.page || tr.card || dx.born != null || dx.fly != null || cf.busy
    LaunchedEffect(busy, dx.fresh, shown, tr.note) { if (!busy && dx.fresh.isNotEmpty() && tr.note == null) { kotlinx.coroutines.delay(if (shown != null) 3200 else 700); dx.show() } }
    LaunchedEffect(busy, tr.queue) { if (!busy && tr.queue.isNotEmpty() && tr.note == null) { kotlinx.coroutines.delay(if (shown != null) 3400 else 900); tr.note = tr.queue.first() } }

    val info = currentWindowAdaptiveInfoV2()
    val hinge = hingeOf(info); val edge = remember { StageEdge() }
    val c = pour
    val scaleOnes = remember(records) { records.filter { it.fromScale } }
    val bookOnes = remember(records) { records.count { !it.fromScale } }
    /** 다른 화면에서 누른 기록: 그 기록을 내린 메뉴에서 열기 */
    fun openRecord(id: String) { record = id; if (vm.ui.idle && records.find { it.id == id }?.fromScale == true) { tab = 0; part = 1 } else { tab = 1; bookPart = 1 } }
    val shotBook = com.keendult.pour.test.ui.ShotBook(vm.shots, vm::deleteShot, vm::measure)
    val dexActs = com.keendult.pour.test.ui.DexActs({ dx.at = null; openRecord(it) }, { dx.at = null; again(it) }, { b -> dx.at = null; br.later = b.id; toBook(); vm.scale.say("레시피를 고르면 이 원두로 맞춰 둘게요") }, { dx.at = null; sh.form() }, { com.keendult.pour.test.ui.greenLands(sh.green.green.book.value)[it] }, { sh.goTo = GreenKey(it) })
    val grindShot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { gv.shot(it) }
    val grindPick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(gv::open) }
    val sheetSave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { it?.let(gv::writeSheet) }
    val grindActs = GrindActs(
        { try { grindShot.launch(gv.shotUri()) } catch (_: Exception) { vm.scale.say("카메라 앱을 열지 못했어요 · 앨범에서 사진을 골라 주세요") } },
        { grindPick.open(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) { vm.scale.say(NO_ALBUM) } },
        { sheetSave.open(GrindViewModel.SHEET_PDF) { vm.scale.say(NO_FILES) } },
        { try { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, gv.shareSheet()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "시트 보내기")); gv.close() } catch (_: Exception) { vm.scale.say("보낼 앱을 열지 못했어요 · 파일로 저장해 주세요") } },
        { sh.picker = Picker(false, "원두 고르기", gv.meta.beanId, none = "원두 적지 않기") { id, _ -> gv.meta = gv.meta.copy(beanId = id, bean = id?.let { sh.shelf.bean(it)?.name }.orEmpty()) } },
        { gv.leave(); openRecord(it.id) },
    )
    fun tryIt(f: com.keendult.pour.test.data.Feat) {
        tr.page = false; if (br.open) br.close(); vm.closeResult(); cmpB = null; rc.sheet = null; settings = false
        when (f) {
            com.keendult.pour.test.data.Feat.RECIPE, com.keendult.pour.test.data.Feat.BOOK -> { tab = 1; bookPart = 0; vm.scale.say(if (f == com.keendult.pour.test.data.Feat.BOOK) "레시피를 열고 책처럼 보기를 눌러요" else "내릴 레시피를 골라요") }
            com.keendult.pour.test.data.Feat.TASTE, com.keendult.pour.test.data.Feat.COMPARE -> { val r = records.maxByOrNull { it.date }; if (r == null) { tab = 1; bookPart = 0; vm.scale.say("한 잔 내린 뒤에 할 수 있어요") } else if (f == com.keendult.pour.test.data.Feat.COMPARE) compare(r) else openRecord(r.id) }
            com.keendult.pour.test.data.Feat.BEAN -> { tab = 2; sh.showPart(0); sh.form() }
            com.keendult.pour.test.data.Feat.WATER -> { tab = 2; sh.showPart(2) }
            com.keendult.pour.test.data.Feat.PORTION -> { tab = 2; sh.showPart(1) }
            com.keendult.pour.test.data.Feat.GRIND -> tab = 3
            com.keendult.pour.test.data.Feat.NOTES -> { tab = 0; part = 2 }
            com.keendult.pour.test.data.Feat.MINE -> { tab = 1; bookPart = 0; rc.sheet = RecipeSheet.Form(null, false) }
            com.keendult.pour.test.data.Feat.PEOPLE -> { tab = 1; bookPart = 2 }
            com.keendult.pour.test.data.Feat.CUPPING -> tab = 4
        }
    }
    val linkable = scale.link == Link.OFF && vm.scale.known().isEmpty()
    androidx.compose.runtime.CompositionLocalProvider(LocalEst provides { est.est(it) }, LocalHinge provides hinge, LocalStageEdge provides edge) { Box(Modifier.fillMaxSize().background(c.bg)) {
        // 푸어를 기다릴 때(레시피)나 붓기 시작한 순간(레시피 없이)부터 추출 화면이 메뉴 자리까지 다 씀
        val full = tab == 0 && com.keendult.pour.test.ui.canFill() && (vm.ui.guide?.phase?.let { it != com.keendult.pour.test.scale.Phase.PREP } ?: vm.ui.running)
        Shell(tab, ::toTab, full, vm.ui.guide == null) {
            when (tab) { 0 -> if (part == 2 && vm.ui.idle) {
                androidx.activity.compose.BackHandler { part = 0 }
                PracticeTab(pr, records, scale, scaleOnes.size + vm.shots.size, ::toPart, ::openScale)
            } else if (part == 1 && vm.ui.idle) Column(Modifier.fillMaxSize()) {
                androidx.activity.compose.BackHandler { part = 0 }
                ScaleBar(1, scaleOnes.size + vm.shots.size, ::toPart)
                RecordsTab(records, { bk.open = true }, record, { record = null }, ::bean, ::water, acts, if (essoLast) "e" else "s", shotBook) { vm.delete(it) }
            } else { if (part == 3 && vm.ui.idle) androidx.activity.compose.BackHandler { part = 0 }; ScaleScreen(
                vm.ui, scale, vm::time,
                ScaleActions(
                    vm::startStop, vm::tare, vm::reset, vm::toggleAuto,
                    openScale = ::openScale, recipe = { rc.sheet = RecipeSheet.Pick }, pickAt = { rc.pickAt = it }, part = ::toPart, at = if (part == 3) 3 else 0, tryShot = vm::tryShot, line = vm::shotLine, count = scaleOnes.size + vm.shots.size, gauge = press.link == Link.ON, shot = { vm.askShot() }, cup = { if (scale.demo || scale.mug?.link == Link.CONNECTING) addCup() else sh.learn(Guide.DUAL, ::addCup) }, settings = { settings = true }, gearAt = { td.gear = it }, gulp = td.gulp,
                    noScale = if (linkable && vm.ui.idle) ({ tab = 1 }) else null,
                ), hinge, past = remember(scaleOnes) { scaleOnes.filter { it.samples.size > 2 }.maxByOrNull { it.date } }, card = card,
            ) }
            1 -> if (bookPart == 2) {
                androidx.activity.compose.BackHandler { bookPart = 0 }
                CommunityTab(cm, hot, bookOnes, { bookPart = it }, records, rc.book.all, br.flavors, ::fromBook)
            } else if (bookPart == 1) Column(Modifier.fillMaxSize()) {
                androidx.activity.compose.BackHandler { bookPart = 0 }
                BookBar(1, bookOnes, { bookPart = it })
                RecordsTab(records, { bk.open = true }, record, { record = null }, ::bean, ::water, acts, "b", shotBook) { vm.delete(it) }
            } else RecipeTab(rc, records, scale.link == Link.ON, bookOnes, { bookPart = it }, hot?.let { it.name to cm.week!!.left(System.currentTimeMillis()) }, { rc.reading = it }, td, sh.shelf.bean(br.later)?.let { b -> b.card?.recipe(b)?.let { it to { roast(b) } } }) { fromBook(it) }
            2 -> ShelfTab(sh, dx, cf, records, dexActs, ::roast) { openRecord(it) }
            3 -> GrindTab(gv, records, grindActs) { g, um -> MillOthers(cm, g, um) }
            else -> CuppingTab(cv, scale, cupActs)
            }
        }
        rc.reading?.let { r -> BookScreen(r, records, { rc.reading = null }) { a, t, g, s, d -> rc.keepBook(r, a, t, g, s, d) { record = it; tab = 1; bookPart = 1; vm.scale.say("책 기록을 남겼어요") } } }
        sh.portion?.let { PortionScreen(it, scale, PortionActions(sh::portionRecord, sh::portionZero, sh::portionUndo, sh::portionClose, ::openScale)) }
        if (br.open) {
            val beans by sh.shelf.beans.collectAsStateWithLifecycle(); val waters by sh.shelf.waters.collectAsStateWithLifecycle()
            BrewScreen(br, rc.book, scale, beans, waters, records, BrewPicks(
                { pickBean(sh, br.setup.bean?.let { i -> if (br.setup.pack > 0) "$i#${br.setup.pack}" else i }, br::pickBean) }, { sh.picker = Picker(false, "섞을 원두 고르기", br.setup.mix, none = "섞지 않기") { i, _ -> br.pickMix(i.takeIf { it != br.setup.bean }) } },
                { pickWater(sh, br.setup.water, br.setup.bean) { br.pickWater(it) } }, ::openScale,
                { v -> br.recipe?.let { r -> rc.coffee(r, v); br.band = v?.let { it to it } ?: r.cupTarget } }, ::roast,
            ), hinge, { vm.scale.say(SAVED) }) { r -> RecordDetail(r, false, { br.close(); vm.scale.say(SAVED) }, { br.close(); vm.delete(it) }, ::bean, ::water, acts = acts, fresh = true) }
        }
        if (cv.open) CuppingScreen(cv, scale, cupActs)
        CuppingPanels(cv, records, cupActs)
        GrindScreen(gv, records, grindActs)
        GrindPanels(gv, grindActs)
        // 저울 화면에서 레시피로 내린 결과 (이미 저장됨)
        vm.result?.let { id -> records.find { it.id == id } }?.let { r ->
            androidx.activity.compose.BackHandler { vm.closeResult(); vm.scale.say(SAVED) }
            Box(Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
                RecordDetail(r, false, { vm.closeResult(); vm.pick(null); vm.scale.say(SAVED) }, { vm.closeResult(); vm.delete(it) }, ::bean, ::water, acts = RecordActs(records, br::edit, { vm.closeResult() }, acts.est, br.flavors, share = ::share, label = ::label, compare = ::compare, advise = adv::open, adviser = adv.who, helper = ai.pals, bed = br.bed, say = vm.scale::say, growth = pr::growth), fresh = true)
            }
        }
        CommunityScreens(cm, records, sh.shelf.beans.collectAsStateWithLifecycle().value, rc.book.all, br.flavors)
        CommunityPanels(cm, records, CmActs({ e -> if (vm.follow(e.record())) { cm.close(); tab = 0; part = 0 } }, vm.scale::say))
        records.find { it.id == cmpA }?.let { a -> records.find { it.id == cmpB }?.let { b2 ->
            androidx.activity.compose.BackHandler { cmpB = null }
            Box(Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing)) { com.keendult.pour.test.ui.CompareScreen(a, b2, { cmpB = null }) { cmpPick = true } }
        } }
        BottomPanel(cmpPick, { cmpPick = false }) { records.find { it.id == cmpA }?.let { a -> com.keendult.pour.test.ui.ComparePick(a, records, cmpB, { cmpPick = false }) { cmpB = it; cmpPick = false } } }
        PracticeScreens(pr, records, ::openScale)
        PracticePanels(pr, scale.link == com.keendult.pour.test.scale.Link.ON, ::openScale)
        ScalePanel(
            picking, if (forCup) mug else scale, if (forCup) emptyMap() else vm.scale.known(), { picking = false; vm.scale.stopPicking(); cup.stopPicking(); if (allowed()) vm.scale.autoConnect() },
            { a, n -> picking = false; (if (forCup) cup else vm.scale).connect(a, n) }, { if (press.demo) vm.gaugeOff(); vm.scale.disconnect() }, vm.scale::forget, vm.scale::startDemo,
            forCup, CupActs({ sh.learn(Guide.DUAL, ::addCup) }, { picking = false; vm.checking = true }, cup::disconnect) { picking = false; cup.stopPicking(); sh.showGuide(Guide.DUAL, ::addCup) }, vm.bookFirst, vm::startWithBook,
            { picking = false; vm.scale.stopPicking(); cup.stopPicking(); if (allowed()) vm.scale.autoConnect(); fb.open(FeedbackViewModel.SCALE) }, ::openPlace,
        )
        com.keendult.pour.test.ui.ShotPanels(vm)
        BottomPanel(vm.checking, { vm.checking = false }) { CupCheck({ vm.scale.raw to cup.raw }, vm::swap) { vm.checking = false } }
        com.keendult.pour.test.ui.SettingsPanel(settings, vm.bookFirst, vm::startWithBook, { settings = false; sh.guides = true }, { settings = false; bk.open = true }, { settings = false; fb.open() }, cm::plan, listOf(adv.who, if (ai.pals.isEmpty()) "" else "PC의 ${ai.pals}").filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "조언 받기, PC의 AI와 함께 보기" }, ai.state.offers.size, watch.word(), { settings = false; wrist = true }, tr.word, { settings = false; tr.page = true }, { settings = false; ai.page = LinkPage.Hub }, { settings = false; ai.page = LinkPage.Box }) { settings = false }
        val askWatch = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { app.watch.look() }
        com.keendult.pour.test.ui.WatchScreen(wrist, watch, remember { app.watch.let { w -> com.keendult.pour.test.ui.WatchActs({ if (allowed()) w.look() else askWatch.launch(BLE_PERMS) }, w::unlook, w::pick, w::forget, w::buzz, w::tap, w::test) } }) { wrist = false }
        com.keendult.pour.test.ui.LinkScreens(ai, adv.ai, adv::choose, beans = sh.shelf.beans.collectAsStateWithLifecycle().value, rc::save, rc::newId)
        if (first != First.OFF) {
            val hi = HelloActs(
                { if (allowed()) vm.scale.wake(); first = First.SCALE }, { val on = scale.link == Link.ON; greeted(); if (!on) vm.startWithBook(true); tab = 1; bookPart = 0 }, { bk.open = true }, { first = First.HELLO },
                { prefs.edit().putBoolean("asked", true).apply(); ask.launch(BLE_PERMS) },
                { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null))) },
                { askBlue() }, { greeted(); tab = 0; part = 0 }, ::openPlace,
            )
            when (first) { First.HELLO -> HelloScreen(hi); First.SCALE -> FirstScale(scale, vm.ui, vm::time, may, refused, blue, hi); else -> Box(Modifier.fillMaxSize().background(c.bg)) }
        }
        val kept by bk.kept.collectAsStateWithLifecycle()
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(bk::read) }
        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(bk::write) }
        val beans by sh.shelf.beans.collectAsStateWithLifecycle(); val waters by sh.shelf.waters.collectAsStateWithLifecycle()
        BackupPanel(bk.open, bk.busy, records.size, kept.copy(beans = beans.size, waters = waters.size), bk.incoming, bk.keepMine, { bk.keepMine = it }, { pick.open(arrayOf("*/*")) { vm.scale.say(NO_FILES) } }, bk::apply, { save.open(bk.fileName()) { vm.scale.say(NO_FILES) } }, bk::close)
        val free = vm.ui.finished?.takeIf { it.recipe == null }
        // 따라 내렸으면 그 기록의 레시피를 미리 붙여 둠
        LaunchedEffect(free) { free?.ghost?.let { g -> if (vm.useRecipe == null) vm.useRecipe = rc.book.all.find { it.id == g.rid } ?: rc.book.all.find { it.name == g.name } } }
        val b = vm.useBean?.let { u -> beans.find { it.id == u.first } }
        ResultPanel(
            free, b, vm.useBean?.second ?: 0, waters.find { it.id == vm.useWater }, waters.isNotEmpty(),
            { pickBean(sh, vm.useBean?.let { (i, no) -> if (no > 0) "$i#$no" else i }) { i, no -> vm.useBean = i?.let { it to no } } },
            { pickWater(sh, vm.useWater, b?.id) { vm.useWater = it } },
            vm.useRecipe, { rc.sheet = RecipeSheet.Attach }, vm.lastDose, vm::save, vm::discard,
        )
        RecipePanels(rc, PickMore(records, scale.link == Link.ON && mug.link == Link.ON, { if (vm.follow(it)) { rc.sheet = null; tab = 0 } }, vm.recipe?.name) { vm.useRecipe = it }, ::brew)
        val hap = LocalHapticFeedback.current
        com.keendult.pour.test.ui.DexPanel(dx, cf, tab == 2 && sh.part == 3, records, shelfBeans, dexActs)
        com.keendult.pour.test.ui.CafePanels(cf, vm.scale::say)
        com.keendult.pour.test.ui.StartPanel(br)
        com.keendult.pour.test.ui.BedPanel(br.bed)
        ShelfPanels(sh, records, { !vm.ui.idle || br.open || cv.open || pr.open }, { l, r -> sh.sheet = null; cm.register(r, true); qrFor = l to cm.onList }, { openRecord(it) }) { hap.performHapticFeedback(HapticFeedbackType.LongPress) }
        com.keendult.pour.test.ui.GuidePanels(sh)
        com.keendult.pour.test.ui.TodayPanel(td, records, shelfNow, nextUp, br.wish, { br.wish(it) }, ::toBook, ::newBean)
        // 안내 끝의 '저울을 켜 주세요': 그 화면을 보는 동안 권한이나 블루투스를 켜면 바로 찾음
        LaunchedEffect(td.power) { while (td.power) { val a = may && blue; may = allowed(); blue = vm.scale.bluetoothOn; if (may && blue && !a) vm.scale.wake(); kotlinx.coroutines.delay(400) } }
        com.keendult.pour.test.ui.FirstGuides(td, scale, tab == 0, com.keendult.pour.test.ui.PowerActs(may, refused, blue, { prefs.edit().putBoolean("asked", true).apply(); ask.launch(BLE_PERMS) }, { askBlue() }, { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null))) }, ::openPlace), ::toBook)
        if (tab == 0 && part == 0 && !settings) com.keendult.pour.test.ui.GearNote(td)
        com.keendult.pour.test.ui.AdviceScreens(adv, ai.state, { adv.close(); ai.page = LinkPage.Box }, { ai.link.turn(true) }, records, beans, rc.book.all, rc::save, rc::newId) { fb.tell("기록", it) }
        com.keendult.pour.test.ui.FeedbackPanel(fb)
        ResumePanel(left, { if (vm.scale.live) vm.scale.raw else null },
            { k -> left = null; if (k.kind == Kept.BOOK) { tab = 1; bookPart = 0; br.resume(k, false) } else { tab = 0; part = 0; vm.resume(k, false) } },
            { k -> left = null; if (k.kind == Kept.BOOK) { tab = 1; bookPart = 0; br.resume(k, true) } else { tab = 0; part = 0; vm.resume(k, true) } },
        ) { left = null; app.holding = false; app.running.clear(); vm.scale.say("내리던 것을 버렸어요") }
        com.keendult.pour.test.ui.TriedScreen(tr, ::tryIt)
        val cheer = pr.up
        cheer?.let { (n, sc) -> com.keendult.pour.test.ui.LevelUp(n, sc, if (shown != null) "결과 보기" else "계속") { pr.up = null } }
        if (cupOn && cheer == null) br.cup?.let { c -> com.keendult.pour.test.ui.CupScene(remember(c) { br.story(c) }, if (shown != null) "결과 보기" else "계속") { br.cup = null } }
        dx.born?.let { l -> com.keendult.pour.test.ui.LandScene(l, dx.dex.lands.size, { dx.told() }) { from -> dx.put(from); if (br.result != null) br.close(); if (vm.result != null) { vm.closeResult(); vm.pick(null) }; settings = false; tab = 2; sh.showPart(3) } }
        com.keendult.pour.test.ui.DexFlight(dx)
        val toBoard = { settings = false; tab = 2; sh.showPart(3); dx.at = null; dx.part = 2 }
        cf.won?.let { w -> com.keendult.pour.test.ui.StampScene(w, { cf.won = null; toBoard() }, { b -> cf.won = null; toBoard(); sh.form(title = b) }) { from -> cf.put(from); toBoard() } }
        com.keendult.pour.test.ui.CafeFlight(cf)
        com.keendult.pour.test.ui.FinishScene(tr, if (cm.me.fixed) cm.me.who else "") { b -> try { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, tr.picture(b)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "그림 보내기")) } catch (_: Exception) { vm.scale.say("보낼 앱을 열지 못했어요") } }
        // 왼쪽 판이 있고 폭 880 이상이면 소메뉴와 설정 사이 빈자리에, 아니면 첫 줄 바로 아래에(폰의 다섯 메뉴에서는 소메뉴를 가리지 않게 그 아래). 어느 쪽이든 본문을 되도록 안 가림
        val side = com.keendult.pour.test.ui.sideMenu(); val left = with(androidx.compose.ui.platform.LocalDensity.current) { edge.x.coerceAtLeast(0f).toDp() }
        // 왼쪽 판이 있는 화면의 목록 메뉴에서는 첫 달성 알림을 왼쪽 목록 맨 아래에: 두 줄이라 제목 줄에 두면 오른쪽 기록 이름을 덮음
        val low = side && hinge == null && tab != 0 && !br.open && br.result == null && vm.result == null && !cv.open && !gv.full && cm.step == null && rc.reading == null && sh.portion == null
        val firstNote = @Composable { m: Modifier -> tr.note?.let { f -> androidx.compose.runtime.key(f) { com.keendult.pour.test.ui.FirstNote(f, tr.count(f), tr.next, m, low, { val n = tr.next; tr.told(f); if (n == null) tr.openCard() else tryIt(n) }) { tr.told(f) } } } }
        val roomy = side && hinge == null && androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 880
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).then(if (roomy) (if (tab == 1) Modifier.padding(start = left + 346.dp, end = 58.dp) else Modifier.padding(start = left + 288.dp, end = 150.dp)) else Modifier.padding(start = if (side) left else 0.dp, top = if (side || br.open || rc.reading != null || sh.portion != null) 56.dp else 102.dp)), if (roomy) Alignment.TopEnd else Alignment.TopCenter) {
            SnackbarHost(snack, Modifier.widthIn(max = 460.dp)) { androidx.compose.material3.Snackbar(it, shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), actionColor = androidx.compose.ui.graphics.Color(0xFFFFA24D)) }
            if (!low) firstNote(Modifier.padding(horizontal = 14.dp))
        }
        if (low) Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = left + 16.dp, bottom = 16.dp), Alignment.BottomStart) { firstNote(Modifier.widthIn(max = 328.dp)) }
    } }
}

/** 결과 화면을 나갈 때. 저장은 끝난 순간 이미 되어 있음 */
private const val SAVED = "기록에 저장했어요"
private const val LEAVE = "한 번 더 누르면 앱이 닫혀요"

private fun pickBean(sh: ShelfViewModel, now: String?, f: (String?, Int) -> Unit) { sh.picker = Picker(false, "원두 고르기", now, packs = true, none = "원두 고르지 않기", onPick = f) }
private fun pickWater(sh: ShelfViewModel, now: String?, bean: String?, f: (String?) -> Unit) { sh.picker = Picker(true, "물 고르기", now, none = "물 고르지 않기", forBean = bean) { i, _ -> f(i) } }

/** 메뉴: 폰은 아래, 넓은 화면은 옆 (창 크기에 따라 저절로) */
@Composable
fun Shell(tab: Int, onTab: (Int) -> Unit, full: Boolean = false, /** 레시피 없이: 물줄기가 잡히면 바로 */ quick: Boolean = false, content: @Composable () -> Unit) {
    val c = pour; val edge = LocalStageEdge.current
    if (com.keendult.pour.test.ui.sideMenu()) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize().background(c.bg)) {
            com.keendult.pour.test.ui.SideMenu(tab, onTab)
            androidx.compose.runtime.CompositionLocalProvider(com.keendult.pour.test.ui.LocalSide provides true, com.keendult.pour.test.ui.LocalInPage provides true) { Box(Modifier.weight(1f).fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).onGloballyPositioned { val at = it.positionInWindow(); edge.y = at.y; edge.x = at.x }) { content() } }
        }
        return
    }
    // 아래 메뉴는 [full]이면 밑으로 내려가고, 그만큼 화면이 이어서 길어짐
    val ms = com.keendult.pour.test.ui.fillMs(full, quick); val k = androidx.compose.animation.core.animateFloatAsState(if (full) 1f else 0f, androidx.compose.animation.core.tween(ms), label = "menu")
    val gone by remember { androidx.compose.runtime.derivedStateOf { k.value >= 1f } }   // 다 내려간 메뉴는 없앰(화면 읽어 주기에도 안 잡힘)
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout); val foot = bars.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    var tall by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val type = androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2())
    val rail = type == androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.NavigationRail || type == androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.WideNavigationRailCollapsed || type == androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.WideNavigationRailExpanded   // 반쯤 접어 세운 폴드: 메뉴가 왼쪽
    val pad = bars.only(WindowInsetsSides.Top + if (rail) WindowInsetsSides.End + WindowInsetsSides.Bottom else WindowInsetsSides.Horizontal)
    androidx.compose.ui.layout.Layout({
        androidx.compose.runtime.CompositionLocalProvider(com.keendult.pour.test.ui.LocalInPage provides true, com.keendult.pour.test.ui.LocalFill provides com.keendult.pour.test.ui.Fill(full, ms, with(androidx.compose.ui.platform.LocalDensity.current) { (tall - foot).coerceAtLeast(0).toDp() })) {
            Box(Modifier.windowInsetsPadding(pad).consumeWindowInsets(bars.only(WindowInsetsSides.Bottom)).onGloballyPositioned { val at = it.positionInWindow(); edge.y = at.y; edge.x = at.x }) { content() }
        }
        Box(Modifier.onSizeChanged { if (it.height > 0) tall = it.height }) { if (!gone) androidx.compose.material3.adaptive.navigationsuite.NavigationSuite(
            layoutType = type,
            colors = NavigationSuiteDefaults.colors(navigationBarContainerColor = c.bg, navigationRailContainerColor = c.bg),
        ) {
            com.keendult.pour.test.ui.MENUS.forEachIndexed { i, (l, ic) ->
                item(tab == i, { onTab(i) }, { Glyph(ic, null) }, label = { Capped { Text(l) } })
            }
        } }
    }, Modifier.fillMaxSize().background(c.bg)) { m, q ->
        if (rail) {
            val side = m[1].measure(q.copy(minWidth = 0, minHeight = q.maxHeight)); val body = m[0].measure(androidx.compose.ui.unit.Constraints.fixed((q.maxWidth - side.width).coerceAtLeast(0), q.maxHeight))
            return@Layout layout(q.maxWidth, q.maxHeight) { side.placeRelative(0, 0); body.placeRelative(side.width, 0) }
        }
        val menu = m[1].measure(q.copy(minWidth = q.maxWidth, minHeight = 0)); val v = k.value; val low = if (menu.height == 0) foot else Math.round(menu.height + (foot - menu.height) * v)
        val main = m[0].measure(androidx.compose.ui.unit.Constraints.fixed(q.maxWidth, (q.maxHeight - low).coerceAtLeast(0)))
        layout(q.maxWidth, q.maxHeight) { main.place(0, 0); if (v < 1f) menu.place(0, q.maxHeight - menu.height + Math.round(menu.height * v)) }
    }
}

@Serializable internal data object ListKey : NavKey
@Serializable internal data class DetailKey(val id: String) : NavKey

/** 좁으면 목록 → 상세로 넘어가고, 넓으면 나란히 (구글 android/skills 적응형 안내의 목록-상세) */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun RecordsTab(
    records: List<Record>, onBackup: () -> Unit, first: String? = null, onOpened: () -> Unit = {}, onBean: (Record) -> Unit = {}, onWater: (Record) -> Unit = {}, acts: RecordActs = RecordActs(), /** 처음에 어디서 내린 기록만 볼지 */ kind: String = "", shots: com.keendult.pour.test.ui.ShotBook = com.keendult.pour.test.ui.ShotBook(), onDelete: (String) -> Unit,
) {
    val stack = rememberNavBackStack(ListKey); var only by rememberSaveable(kind) { mutableStateOf(kind) }
    val list = remember(records, only) { when (only) { "s" -> records.filter { it.fromScale }; "b" -> records.filter { !it.fromScale }; "e" -> emptyList(); else -> records } }
    LaunchedEffect(first) { if (first != null) { while (stack.size > 1) stack.removeLastOrNull(); stack.add(DetailKey(first)); onOpened() } }
    val directive = paneDirective()
    val two = directive.maxHorizontalPartitions > 1
    val open = (stack.lastOrNull() as? DetailKey)?.id
    val lead = if (only == "e" || only.isEmpty()) shots.all.firstOrNull() else null   // 넓은 화면에서 먼저 보여 줄 샷
    NavDisplay(
        backStack = stack, onBack = { stack.removeLastOrNull() },
        sceneStrategies = listOf(rememberListDetailSceneStrategy<NavKey>(directive = directive)),
        entryProvider = entryProvider {
            entry<ListKey>(metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { val f = list.firstOrNull(); if (lead != null && (f == null || lead.date > f.date)) com.keendult.pour.test.ui.ShotDetail(lead, shots, false) {} else if (f == null) Empty("기록을 고르면 여기에 나와요") else androidx.compose.runtime.key(f.id) { RecordDetail(f, false, {}, onDelete, onBean, onWater, acts = acts) } })) {
                RecordList(list, if (two) open ?: list.firstOrNull().let { f -> if (lead != null && (f == null || lead.date > f.date)) lead.id else f?.id } else null, { id -> if (stack.lastOrNull() is DetailKey) stack.removeLastOrNull(); stack.add(DetailKey(id)) }, onBackup, kind = only, onKind = { only = it }, shots = shots.all)
            }
            entry<DetailKey>(metadata = ListDetailSceneStrategy.detailPane()) { k ->
                shots.all.find { it.id == k.id }?.let { com.keendult.pour.test.ui.ShotDetail(it, shots, !two) { stack.removeLastOrNull() }; return@entry }
                RecordDetail(records.find { it.id == k.id }, !two, { stack.removeLastOrNull() }, { stack.removeLastOrNull(); onDelete(it) }, onBean, onWater, acts = acts)
            }
        },
    )
}
