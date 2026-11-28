package com.codescene.handy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.ui.AppViewModel
import com.codescene.handy.ui.screens.AnalysisUi
import com.codescene.handy.ui.screens.CampaignUi
import com.codescene.handy.ui.screens.ProjectScreen
import com.codescene.handy.ui.screens.ProjectsScreen
import com.codescene.handy.ui.theme.CodeSceneTheme
import com.codescene.handy.ui.theme.Cs

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(applicationContext)
        val lastCrash = CrashLog.take(this)
        enableEdgeToEdge()
        setContent {
            CodeSceneTheme {
                var crash by remember { mutableStateOf(lastCrash) }
                crash?.let { CrashDialog(it) { crash = null } }
                Box(Modifier.fillMaxSize().background(Cs.Bg).navigationBarsPadding()) {
                    val report = vm.report
                    if (report == null) {
                        ProjectsScreen(
                            state = vm.projects,
                            isDemo = vm.isDemo,
                            authMessage = vm.authMessage,
                            signingIn = vm.signingIn,
                            onOpen = vm::open,
                            onSignIn = { openBrowser(vm.beginSignIn()) },
                            onSignOut = vm::signOut,
                            onRefresh = vm::loadProjects,
                            accounts = vm.accounts,
                            switchingTo = vm.switchingTo,
                            onSwitchAccount = vm::switchAccount,
                        )
                    } else {
                        BackHandler { vm.close() }
                        ProjectScreen(
                            report, vm.isDemo, onBack = vm::close,
                            analysis = AnalysisUi(
                                status = vm.analysisStatus,
                                running = vm.analysisRunning,
                                askForPat = vm.askForPat,
                                hasPat = vm.hasPat,
                                onRun = vm::requestRunAnalysis,
                                onSavePat = vm::savePatAndRun,
                                onDismissPat = vm::dismissPat,
                                onForgetPat = vm::forgetPat,
                            ),
                            campaign = CampaignUi(
                                goal = vm.campaignGoal,
                                onGoalChange = vm::setGoal,
                                findings = vm.findings,
                                onLoadFindings = vm::loadFindings,
                            ),
                        )
                    }
                }
            }
        }
    }

    // codescene-handy://oauth only brings the app back to the front after sign-in;
    // the code itself arrives through the loopback receiver.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun openBrowser(uri: android.net.Uri) {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, uri)
    }
}

@Composable
private fun CrashDialog(report: String, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Cs.Card,
        title = { Text("The app crashed last time", color = Cs.TextPrimary) },
        text = {
            Column {
                Text("Copy this report and share it to get the bug fixed.", color = Cs.TextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(report, color = Cs.TextPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { clipboard.setText(AnnotatedString(report)); onDismiss() }) {
                Text("Copy and close", color = Cs.Aqua)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = Cs.TextSecondary) } },
    )
}
