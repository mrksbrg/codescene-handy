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
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    Tab("Campaign", Icons.Outlined.Flag),
    Tab("Overview", Icons.Outlined.Speed),
    Tab("Hotspots", Icons.Outlined.GridView),
    Tab("Refactor", Icons.Outlined.Build),
    Tab("PRs", Icons.Outlined.Shield),
)

@Composable
fun ProjectScreen(
    state: Loadable<ProjectReport>,
    isDemo: Boolean,
    onBack: () -> Unit,
    analysis: AnalysisUi = AnalysisUi(),
    campaign: CampaignUi = CampaignUi(),
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    if (analysis.askForPat) PatDialog(analysis.onSavePat, analysis.onDismissPat)
    Column(Modifier.fillMaxSize().background(Cs.Bg)) {
        Header(
            canRun = !isDemo && state is Loadable.Ready,
            running = analysis.running,
            onRun = analysis.onRun,
            title = (state as? Loadable.Ready)?.value?.project?.name ?: "",
            subtitle = (state as? Loadable.Ready)?.value?.let { r ->
                val cs = r.assess.codeHealth
                "Code as of ${cs.asOf?.take(10) ?: "—"}" + if (isDemo) " · demo data" else ""
            } ?: "",
            onBack = onBack,
        )
        analysis.status?.let { msg ->
            Row(
                Modifier.fillMaxWidth().background(Cs.Navy).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(msg, color = Cs.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (analysis.hasPat && !analysis.running) {
                    TextButton(onClick = analysis.onForgetPat) { Text("Remove token", color = Cs.Aqua, fontSize = 12.sp) }
                }
            }
        }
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
                        0 -> CampaignTab(state.value, campaign)
                        1 -> OverviewTab(state.value)
                        2 -> HotspotsTab(state.value)
                        3 -> RefactorTab(state.value)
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
private fun Header(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    canRun: Boolean = false,
    running: Boolean = false,
    onRun: () -> Unit = {},
) {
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
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Cs.TextPrimary)
            Text(subtitle, fontSize = 12.sp, color = Cs.TextPrimary.copy(alpha = 0.75f))
        }
        if (canRun) {
            if (running) {
                CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), color = Cs.Aqua, strokeWidth = 2.5.dp)
            } else {
                IconButton(onClick = onRun) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Run analysis", tint = Cs.Aqua)
                }
            }
        }
    }
}

/** State and callbacks for the "run analysis" action. */
data class AnalysisUi(
    val status: String? = null,
    val running: Boolean = false,
    val askForPat: Boolean = false,
    val hasPat: Boolean = false,
    val onRun: () -> Unit = {},
    val onSavePat: (String) -> Unit = {},
    val onDismissPat: () -> Unit = {},
    val onForgetPat: () -> Unit = {},
)

@Composable
private fun PatDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Cs.Card,
        title = { Text("Run a new analysis", color = Cs.TextPrimary) },
        text = {
            Column {
                Text(
                    "Starting an analysis uses CodeScene's REST API, which needs a personal access token. " +
                        "Create one in CodeScene under your user settings and paste it here. " +
                        "It is stored encrypted on this device only.",
                    color = Cs.TextSecondary, fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Personal access token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cs.Aqua, focusedLabelColor = Cs.Aqua, cursorColor = Cs.Aqua,
                        focusedTextColor = Cs.TextPrimary, unfocusedTextColor = Cs.TextPrimary,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(token) }, enabled = token.isNotBlank()) { Text("Save and run", color = Cs.Aqua) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Cs.TextSecondary) } },
    )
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
