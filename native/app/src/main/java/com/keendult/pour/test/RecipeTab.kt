package com.keendult.pour.test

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
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.ui.Empty
import com.keendult.pour.test.ui.RecipeDetail
import com.keendult.pour.test.ui.RecipeList

/** 레시피북: 넓으면 목록과 레시피가 나란히 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun RecipeTab(vm: RecipeViewModel, records: List<Record>, scaleOn: Boolean = true, count: Int = 0, onPart: (Int) -> Unit = {}, challenge: Pair<String, String>? = null, onRead: (Recipe) -> Unit = {}, onBrew: (Recipe) -> Unit) {
    val stack = rememberNavBackStack(ListKey)
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2()).copy(horizontalPartitionSpacerSize = 0.dp)
    val two = directive.maxHorizontalPartitions > 1
    fun back() { if (stack.size > 1) stack.removeLastOrNull() }
    NavDisplay(
        backStack = stack, onBack = { back() }, sceneStrategies = listOf(rememberListDetailSceneStrategy<NavKey>(directive = directive)),
        entryProvider = entryProvider {
            entry<ListKey>(metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { Empty("레시피를 고르면 여기에 자세히 나와요") })) {
                RecipeList(vm, (stack.lastOrNull() as? DetailKey)?.id.takeIf { two }, count, onPart, challenge) { back(); stack.add(DetailKey(it.id)) }
            }
            entry<DetailKey>(metadata = ListDetailSceneStrategy.detailPane()) { k -> RecipeDetail(vm, vm.book.find(k.id), records, !two, ::back, scaleOn, onRead, onBrew) }
        },
    )
}
