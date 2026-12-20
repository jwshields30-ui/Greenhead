package app.greenhead.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Bird ID tab: photo identification, the species guide, and regulations basics. */
@Composable
fun LearnScreen(vm: AppViewModel) {
    val tab by vm.learnTab.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf("Photo ID", "Species", "Regs").forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { vm.setLearnTab(i) }, text = { Text(t) })
            }
        }
        when (tab) {
            0 -> PhotoIdScreen(vm)
            1 -> SpeciesGuideScreen(vm)
            else -> RegsScreen()
        }
    }
}
