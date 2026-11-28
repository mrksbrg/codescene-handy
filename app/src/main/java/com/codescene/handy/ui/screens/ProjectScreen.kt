package com.codescene.handy.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.data.ProjectReport
import com.codescene.handy.ui.Loadable
import com.codescene.handy.ui.theme.Cs

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Overview", Icons.Outlined.Speed),
    Tab("Hotspots", Icons.Outlined.GridView),
    Tab("Refactor", Icons.Outlined.Build),
    Tab("PRs", Icons.Outlined.Shield),
)

@Composable
fun ProjectScreen(state: Loadable<ProjectReport>, isDemo: Boolean, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(Cs.Bg)) {
        Header(
            title = (state as? Loadable.Ready)?.value?.project?.name ?: "",
            subtitle = (state as? Loadable.Ready)?.value?.let { r ->
                val cs = r.assess.codeHealth
                "Code as of ${cs.asOf?.take(10) ?: "—"}" + if (isDemo) " · demo data" else ""
            } ?: "",
            onBack = onBack,
        )
        Box(Modifier.weight(1f)) {
            when (state) {
                Loadable.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is Loadable.Failed -> Text(state.message, color = Cs.Red, modifier = Modifier.padding(24.dp))
                is Loadable.Ready -> AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "tab",
                ) { t ->
                    when (t) {
                        0 -> OverviewTab(state.value)
                        1 -> HotspotsTab(state.value)
                        2 -> RefactorTab(state.value)
                        else -> PrsTab(state.value)
                    }
                }
            }
        }
        NavigationBar(containerColor = Cs.Navy) {
            tabs.forEachIndexed { i, t ->
                NavigationBarItem(
                    selected = tab == i,
                    onClick = { tab = i },
                    icon = { Icon(t.icon, contentDescription = t.label) },
                    label = { Text(t.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Cs.Navy,
                        indicatorColor = Cs.Aqua,
                        selectedTextColor = Cs.Aqua,
                        unselectedIconColor = Cs.TextSecondary,
                        unselectedTextColor = Cs.TextSecondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(Cs.NavyDeep, Cs.TealGrad)))
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Cs.TextPrimary)
        }
        Spacer(Modifier.width(4.dp))
        Column {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Cs.TextPrimary)
            Text(subtitle, fontSize = 12.sp, color = Cs.TextPrimary.copy(alpha = 0.75f))
        }
    }
}

/** Common scroll container for tabs. */
@Composable
fun TabColumn(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        content()
        Spacer(Modifier.height(8.dp))
    }
}
