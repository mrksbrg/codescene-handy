package com.codescene.handy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.data.Account
import com.codescene.handy.data.Project
import com.codescene.handy.ui.Loadable
import com.codescene.handy.ui.theme.Cs
import java.time.Duration
import java.time.Instant

const val DEMO_PROJECT_ID = 86619L

@Composable
fun ProjectsScreen(
    state: Loadable<List<Project>>,
    isDemo: Boolean,
    authMessage: String?,
    signingIn: Boolean,
    onOpen: (Project) -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onRefresh: () -> Unit,
    accounts: List<Account> = emptyList(),
    switchingTo: Long? = null,
    onSwitchAccount: (Account) -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(Cs.Bg)) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(Cs.TealGrad, Cs.NavyDeep)))
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            Eyebrow("CodeScene", color = Cs.Aqua)
            Spacer(Modifier.height(8.dp))
            Text("Your projects", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Cs.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                if (isDemo) "Demo data recorded from the CodeScene MCP"
                else "Live from the CodeScene MCP" + (accounts.firstOrNull { it.current }?.let { " · ${it.name}" } ?: ""),
                color = Cs.TextPrimary.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isDemo) {
                    Pill(if (signingIn) "Signing in…" else "Sign in to CodeScene", Cs.Aqua, filled = true) { onSignIn() }
                } else {
                    Pill("Refresh", Cs.Aqua, filled = true) { onRefresh() }
                    Pill("Sign out", Cs.TextPrimary) { onSignOut() }
                }
            }
            if (!isDemo && accounts.size > 1) {
                Spacer(Modifier.height(16.dp))
                Eyebrow("Account", color = Cs.TextPrimary.copy(alpha = 0.7f))
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    accounts.forEach { a ->
                        val label = when {
                            switchingTo == a.id -> "${a.name}…"
                            a.type == "individual" -> "${a.name} (personal)"
                            else -> a.name
                        }
                        Pill(label, Cs.Aqua, filled = a.current) { onSwitchAccount(a) }
                    }
                }
            }
            authMessage?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Cs.Yellow, fontSize = 13.sp)
            }
        }
        when (state) {
            Loadable.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is Loadable.Failed -> Text(state.message, color = Cs.Red, modifier = Modifier.padding(24.dp))
            is Loadable.Ready -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.value, key = { it.id }) { p ->
                    val openable = p.analysed && (!isDemo || p.id == DEMO_PROJECT_ID)
                    ProjectRow(p, openable, isDemo) { onOpen(p) }
                }
            }
        }
    }
}

@Composable
private fun ProjectRow(p: Project, openable: Boolean, isDemo: Boolean, onClick: () -> Unit) {
    CsCard(Modifier.alpha(if (openable) 1f else 0.55f).then(if (openable) Modifier.clickable(onClick = onClick) else Modifier)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(10.dp).clip(CircleShape)
                    .background(if (!p.analysed) Cs.Red else if (openable) Cs.Aqua else Cs.TextMuted),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, color = Cs.TextPrimary)
                val repos = p.repositories.map { it.substringAfterLast('/').removeSuffix(".git") }
                if (repos != listOf(p.name)) {
                    Text(repos.joinToString(), fontSize = 12.sp, color = Cs.TextSecondary, maxLines = 1)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        !p.analysed -> "Needs a new analysis"
                        !openable && isDemo -> "Sign in to load live data"
                        else -> "Analysed ${ago(p.latestAnalysisAt)}"
                    },
                    fontSize = 12.sp, color = if (!p.analysed) Cs.Red else Cs.TextMuted,
                )
            }
            Icon(
                if (openable) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Outlined.Lock,
                contentDescription = null, tint = Cs.TextSecondary,
            )
        }
    }
}

private fun ago(iso: String?): String {
    val t = iso?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return "—"
    val h = Duration.between(t, Instant.now()).toHours()
    return when {
        h < 1 -> "just now"
        h < 24 -> "${h}h ago"
        h < 24 * 60 -> "${h / 24}d ago"
        else -> "${h / 24 / 30} months ago"
    }
}
