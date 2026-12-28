package com.keendult.pour.test

import com.keendult.pour.test.ui.paneDirective
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.ui.AddWaterPanel
import com.keendult.pour.test.ui.BeanDetail
import com.keendult.pour.test.ui.BeanFormPanel
import com.keendult.pour.test.ui.BeanList
import com.keendult.pour.test.ui.BeanPickPanel
import com.keendult.pour.test.ui.BottomPanel
import com.keendult.pour.test.ui.ChipRow
import com.keendult.pour.test.ui.DexActs
import com.keendult.pour.test.ui.DexSide
import com.keendult.pour.test.ui.DexTab
import com.keendult.pour.test.ui.Empty
import com.keendult.pour.test.ui.PackDetail
import com.keendult.pour.test.ui.PackList
import com.keendult.pour.test.ui.SetupPanel
import com.keendult.pour.test.ui.WaterDetail
import com.keendult.pour.test.ui.WaterFormPanel
import com.keendult.pour.test.ui.WaterList
import com.keendult.pour.test.ui.WaterPickPanel
import com.keendult.pour.test.ui.SubTabs
import com.keendult.pour.test.ui.TopBar
import com.keendult.pour.test.ui.pour
import kotlinx.serialization.Serializable

sealed interface ShelfKey : NavKey
@Serializable internal data object ShelfList : ShelfKey
@Serializable data class BeanKey(val id: String) : ShelfKey
@Serializable data class PackKey(val bean: String, val k: String, val no: Int = 0) : ShelfKey
@Serializable data class WaterKey(val id: String) : ShelfKey
@Serializable data class GreenKey(val id: String) : ShelfKey
/** 실제 로스팅 기록 */
@Serializable data class RoastKey(val id: String) : ShelfKey
/** 원두/도감 안의 갈래. 저장된 번호라 순서를 바꿔도 그대로 둠 */
private const val GREEN = 4

/** 원두/도감: 안에서 원두 · 생두 · 소분 · 물 · 도감. 넓으면 목록과 상세가 나란히 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun ShelfTab(vm: ShelfViewModel, dx: DexViewModel, cf: CafeViewModel, records: List<Record>, dex: DexActs, onRoast: (com.keendult.pour.test.data.Bean) -> Unit = {}, onRecord: (String) -> Unit) {
    val beans by vm.shelf.beans.collectAsStateWithLifecycle()
    val waters by vm.shelf.waters.collectAsStateWithLifecycle()
    val green by vm.green.green.book.collectAsStateWithLifecycle(); val greenReady by vm.green.green.ready.collectAsStateWithLifecycle()
    val ready by vm.shelf.ready.collectAsStateWithLifecycle()
    val stack = rememberNavBackStack(ShelfList)
    val directive = paneDirective()
    val two = directive.maxHorizontalPartitions > 1
    fun open(k: NavKey) { while (stack.size > 1) stack.removeLastOrNull(); stack.add(k) }
    fun back() { if (stack.size > 1) stack.removeLastOrNull() }
    val day = remember(green, beans, records) { com.keendult.pour.test.data.roastDay(green, beans, records) }
    val app = LocalContext.current.applicationContext as PourApp; LaunchedEffect(vm.part == GREEN) { if (vm.part == GREEN) com.keendult.pour.test.roasting.GreenMove.run(app) }
    LaunchedEffect(vm.goTo) { vm.goTo?.let { vm.showPart(when (it) { is PackKey -> 1; is WaterKey -> 2; is GreenKey, is RoastKey -> GREEN; else -> 0 }); if (stack.lastOrNull() is BeanKey && it is PackKey && !two) stack.add(it) else open(it); vm.goTo = null } }
    val top = stack.lastOrNull()
    // 갈래가 바뀌면 앞 갈래의 자세히가 옆에 남지 않게
    LaunchedEffect(vm.part) { val fits = when (stack.lastOrNull()) { is BeanKey -> vm.part == 0; is PackKey -> vm.part == 1; is WaterKey -> vm.part == 2; is GreenKey, is RoastKey -> vm.part == GREEN; else -> true }; dx.at = null; if (!fits) while (stack.size > 1) stack.removeLastOrNull() }
    /** 넓은 화면에서 아무것도 안 골랐을 때 열어 두는 목록의 첫 줄 */
    fun first(): NavKey? = if (!two || !ready) null else when (vm.part) {
        0 -> com.keendult.pour.test.ui.beanOrder(vm, beans).firstOrNull()?.let { BeanKey(it.id) }
        1 -> (vm.place?.takeIf { p -> beans.any { it.live(p).isNotEmpty() } }?.let(::listOf) ?: com.keendult.pour.test.data.PLACES.map { it.first }).firstNotNullOfOrNull { k -> beans.find { it.live(k).isNotEmpty() }?.let { PackKey(it.id, k) } }
        2 -> waters.firstOrNull()?.let { WaterKey(it.id) }
        GREEN -> com.keendult.pour.test.ui.greenOrder(green).firstOrNull()?.let { GreenKey(it.id) }
        else -> null
    }
    /** 도감의 오른쪽 칸: 고른 것, 없으면 다음에 열 산지나 처음 연 산지 */
    val seat = dx.at ?: if (dx.part == 2) "@" + cf.cafes.firstOrNull()?.id.orEmpty() else if (dx.part == 1) com.keendult.pour.test.data.PROCESS_BOOK.let { l -> l.find { it in dx.dex.ways } ?: l[0] } else dx.dex.next(beans).firstOrNull()?.second ?: com.keendult.pour.test.data.AREAS.flatMap { it.second }.let { l -> l.find { it in dx.dex.lands } ?: l[0] }
    val at = if (top == null || top is ShelfList) first() else top
    /** 보던 것 위에 이어서 엶: 생두 → 기록 → 원두, 뒤로 가면 거꾸로. 지나온 것이면 거기로 돌아감 */
    fun on(k: NavKey) {
        if (stack.size == 1 && at != null) stack.add(at)   // 넓은 화면에서 고르지 않고 보던 것
        val i = stack.indexOf(k); if (i < 0) stack.add(k) else while (stack.size > i + 1) stack.removeLastOrNull()
    }
    val detail = @Composable { k: NavKey, back: Boolean -> when (k) {
        is BeanKey -> { val brews = records.filter { r -> r.beanId == k.id || r.uses.any { it.id == k.id } }; val r = green.from(k.id)
            BeanDetail(vm, beans.find { it.id == k.id }, brews, back, ::back, onRoast, r?.let { { com.keendult.pour.test.ui.FromGreen(green, it, brews.size, { g -> on(GreenKey(g)) }, { x -> on(RoastKey(x)) }) { brews.maxByOrNull { b -> b.date }?.let { b -> onRecord(b.id) } } } }, r?.let { { com.keendult.pour.test.ui.CupsToPlan(vm.green, green, it, brews) } }, onRecord) }
        is GreenKey -> com.keendult.pour.test.ui.GreenDetail(vm.green, green, green.bean(k.id), beans, records, if (back) ::back else null, ::back, { on(RoastKey(it)) }, { on(BeanKey(it)) })
        is RoastKey -> com.keendult.pour.test.ui.RoastDetail(vm.green, green, green.roast(k.id), beans, if (back) ::back else null, ::back) { on(BeanKey(it)) }
        is PackKey -> PackDetail(vm, beans.find { it.id == k.bean }, k, records, back, ::back)
        is WaterKey -> WaterDetail(vm, waters.find { it.id == k.id }, waters, records, back, ::back)
        else -> {}
    } }
    NavDisplay(
        backStack = stack, onBack = { back() },
        sceneStrategies = listOf(rememberListDetailSceneStrategy<NavKey>(directive = directive)),
        entryProvider = entryProvider {
            entry<ShelfList>(metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { val f = first(); if (vm.part == 3) androidx.compose.runtime.key(seat) { DexSide(dx, cf, seat, records, beans, dex) } else if (f == null) Empty("고르면 여기에 자세히 나와요") else androidx.compose.runtime.key(f) { detail(f, false) } })) {
                Column(Modifier.fillMaxSize().background(pour.bg)) {
                    TopBar("원두/도감", tabs = { com.keendult.pour.test.ui.MenuTabs(listOf(0 to "원두", GREEN to "생두", 1 to "소분", 2 to "물", 3 to "도감"), vm.part) { while (stack.size > 1) stack.removeLastOrNull(); vm.showPart(it) } }) {
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        if (vm.part == 1) com.keendult.pour.test.ui.HelpButton("소분 안내 보기") { vm.showGuide(Guide.PORTION) }
                    }
                    if (ready) when (vm.part) {
                        0 -> BeanList(vm, beans, (at as? BeanKey)?.id.takeIf { two }, day) { open(BeanKey(it)) }
                        1 -> PackList(vm, beans, (at as? PackKey).takeIf { two }) { open(it) }
                        GREEN -> if (greenReady) com.keendult.pour.test.ui.GreenList(vm.green, green, stack.filterIsInstance<GreenKey>().lastOrNull()?.id.let { it ?: (at as? GreenKey)?.id }.takeIf { two }, vm::say) { open(GreenKey(it)) }
                        3 -> DexTab(dx, cf, beans, remember(green) { com.keendult.pour.test.ui.greenLands(green).keys }, seat.takeIf { two })
                        else -> WaterList(vm, waters, records, (at as? WaterKey)?.id.takeIf { two }) { open(WaterKey(it)) }
                    }
                }
            }
            entry<BeanKey>(metadata = ListDetailSceneStrategy.detailPane()) { k -> detail(k, !two || stack.size > 2) }
            entry<GreenKey>(metadata = ListDetailSceneStrategy.detailPane()) { k -> detail(k, !two || stack.size > 2) }
            entry<RoastKey>(metadata = ListDetailSceneStrategy.detailPane()) { k -> detail(k, !two || stack.size > 2) }
            entry<PackKey>(metadata = ListDetailSceneStrategy.detailPane()) { k -> detail(k, !two) }
            entry<WaterKey>(metadata = ListDetailSceneStrategy.detailPane()) { k -> detail(k, !two) }
        },
    )
}

/** 원두/도감의 창들 (어느 탭에서든 뜸) */
@Composable
fun ShelfPanels(vm: ShelfViewModel, records: List<Record>, brewing: () -> Boolean, onShare: (Sheet.RecordLabel, Record) -> Unit, onRecord: (String) -> Unit, buzz: () -> Unit) {
    val beans by vm.shelf.beans.collectAsStateWithLifecycle()
    val waters by vm.shelf.waters.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val s = vm.sheet
    val kept = androidx.compose.runtime.remember { arrayOfNulls<Any>(4) }   // 닫히는 동안 내용이 먼저 사라지지 않게
    // 라벨은 전체 화면, 나머지는 창. 인쇄 창은 라벨 화면 위에 뜸
    val tag = (s as? Sheet.Print)?.label ?: s as? Sheet.Tag; if (tag != null) kept[2] = tag
    com.keendult.pour.test.ui.FullPanel(tag != null, { vm.sheet = null }) {
        (kept[2] as? Sheet.Tag)?.let { x -> com.keendult.pour.test.ui.LabelScreen(vm, x, records.find { it.id == (x as? Sheet.RecordLabel)?.id }, { vm.sheet = null }, onShare) }
    }
    val pane = s.takeIf { it !is Sheet.Tag }; if (pane != null) kept[0] = pane
    val form = pane is Sheet.BeanForm || pane is Sheet.WaterForm
    // 인쇄 창을 닫으면 라벨 화면으로. 뽑는 중이거나 다 뽑았으면 라벨 화면까지 닫기
    val back = { val x = vm.sheet; vm.sheet = if (x is Sheet.Print && vm.desk.at != com.keendult.pour.test.label.Desk.At.RUN && vm.desk.at != com.keendult.pour.test.label.Desk.At.DONE) x.label else null }
    BottomPanel(pane != null, back, outside = !form, help = if (kept[0] is Sheet.Print && vm.desk.at == com.keendult.pour.test.label.Desk.At.PICK) ({ vm.showGuide(Guide.PRINT) }) else null) {
        when (val x = kept[0] as? Sheet) {
            is Sheet.Setup -> beans.find { it.id == x.bean }?.let { SetupPanel(vm, x, it) { if (brewing()) vm.say("저울 화면의 추출을 먼저 끝내 주세요") else vm.portionOnScale(x, buzz) } }
            is Sheet.Move -> beans.find { it.id == x.bean }?.let { com.keendult.pour.test.ui.MovePanel(vm, x, it) }
            is Sheet.Tag -> {}
            is Sheet.Print -> com.keendult.pour.test.ui.PrintPanel(vm, x.label)
            is Sheet.BeanForm -> BeanFormPanel(vm, x.draft)
            Sheet.AddWater -> AddWaterPanel(vm)
            is Sheet.WaterForm -> WaterFormPanel(vm, x.draft, waters)
            null -> {}
        }
    }
    com.keendult.pour.test.ui.GreenPanels(vm.green, vm::say)
    val green by vm.green.green.book.collectAsStateWithLifecycle(); val day = remember(green, beans, records) { com.keendult.pour.test.data.roastDay(green, beans, records) }
    com.keendult.pour.test.ui.CupsPanel(vm.green, records, onRecord)
    com.keendult.pour.test.ui.RoastDayPanel(vm.green, day) { id -> vm.green.day = false; if (id == null) vm.showPart(GREEN) else vm.goTo = GreenKey(id) }
    val od = vm.order
    com.keendult.pour.test.ui.FullPanel(od.at != null, od::back) { com.keendult.pour.test.ui.OrderScreen(od) }
    com.keendult.pour.test.ui.RoastPanels(vm.cards)
    val a = od.ask; if (a != null) kept[3] = a
    BottomPanel(a != null, { od.ask = null }, outside = a !is OrderAsk.Fix) { (kept[3] as? OrderAsk)?.let { com.keendult.pour.test.ui.OrderAskPanel(od, it, beans, vm::say) } }
    val p = vm.picker; if (p != null) kept[1] = p
    BottomPanel(p != null, { vm.picker = null }) {
        (kept[1] as? Picker)?.let { x ->
            if (x.water) WaterPickPanel(vm, x, waters)
            else BeanPickPanel(vm, x, beans) { vm.scan(ctx, false) { b, q -> vm.picker = null; x.onPick(b.id, q.no); vm.say("${q.no}번 소분 · ${b.label}") } }
        }
    }
}
