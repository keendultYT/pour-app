package com.keendult.pour.test

import com.keendult.pour.test.ui.paneDirective
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.keendult.pour.test.data.Recipe
import com.keendult.pour.test.data.followed
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.ui.Empty
import com.keendult.pour.test.ui.RecipeDetail
import com.keendult.pour.test.ui.RecipeList

/** 레시피북: 넓으면 목록과 레시피가 나란히 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun RecipeTab(vm: RecipeViewModel, records: List<Record>, scaleOn: Boolean = true, count: Int = 0, onPart: (Int) -> Unit = {}, challenge: Pair<String, String>? = null, onRead: (Recipe) -> Unit = {}, today: TodayViewModel? = null, /** 내리기로 고른 원두의 권장 레시피 */ roast: Pair<Recipe, () -> Unit>? = null, onBrew: (Recipe) -> Unit) {
    val stack = rememberNavBackStack(ListKey)
    val directive = paneDirective()
    val two = directive.maxHorizontalPartitions > 1
    fun back() { if (stack.size > 1) stack.removeLastOrNull() }
    NavDisplay(
        backStack = stack, onBack = { back() }, sceneStrategies = listOf(rememberListDetailSceneStrategy<NavKey>(directive = directive)),
        entryProvider = entryProvider {
            entry<ListKey>(metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { val f = if (vm.ready) vm.firstShown(challenge?.first) else null; if (f == null) Empty("레시피를 고르면 여기에 자세히 나와요") else androidx.compose.runtime.key(f.id) { RecipeDetail(vm, f, records, false, {}, scaleOn, onRead, onBrew) } })) {
                RecipeList(vm, if (two) (stack.lastOrNull() as? DetailKey)?.id ?: vm.firstShown(challenge?.first)?.id else null, count, onPart, challenge, !records.followed(), if (today != null && !today.sawBook && !records.followed()) ({ today.power = false; today.guide = if (today.noScale) Guide.BOOK else Guide.FOLLOW }) else null, today?.call ?: 0, { today?.top = it }, roast) { back(); stack.add(DetailKey(it.id)) }
            }
            entry<DetailKey>(metadata = ListDetailSceneStrategy.detailPane()) { k -> RecipeDetail(vm, vm.book.find(k.id), records, !two, ::back, scaleOn, onRead, onBrew) }
        },
    )
}

/** 목록 맨 위 레시피 (넓은 화면에서 처음 열어 둠) */
internal fun RecipeViewModel.firstShown(challenge: String?): Recipe? {
    if (!ready) return null
    val searching = !search.isNullOrBlank(); val list = listed()
    if (challenge != null && !searching && !favOnly && drip == null && tag.isEmpty()) book.all.find { it.name == challenge }?.let { return it }
    return if (searching || favOnly) list.firstOrNull() else book.grouped(list).firstNotNullOfOrNull { it.firstOrNull() }
}
