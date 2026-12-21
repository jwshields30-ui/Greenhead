package app.greenhead.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Field tools tab, in this order. Index 0 (Photo ID) is opened from the Hunt screen. */
val toolTabs = listOf("Photo ID", "Species", "Spread", "Shot lab", "Calls", "Water", "Regs")

@Composable
fun LearnScreen(vm: AppViewModel) {
    val tab by vm.learnTab.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            toolTabs.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { vm.setLearnTab(i) }, text = { Text(t) })
            }
        }
        when (toolTabs.getOrNull(tab)) {
            "Photo ID" -> PhotoIdScreen(vm)
            "Species" -> SpeciesGuideScreen(vm)
            "Spread" -> SpreadStudioScreen()
            "Shot lab" -> ShotLabScreen()
            "Calls" -> CallCoachScreen()
            "Water" -> FindWaterScreen(vm)
            else -> RegsScreen()
        }
    }
}
