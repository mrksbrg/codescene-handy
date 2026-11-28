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
import com.codescene.handy.ui.AppViewModel
import com.codescene.handy.ui.screens.AnalysisUi
import com.codescene.handy.ui.screens.ProjectScreen
import com.codescene.handy.ui.screens.ProjectsScreen
import com.codescene.handy.ui.theme.CodeSceneTheme
import com.codescene.handy.ui.theme.Cs

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CodeSceneTheme {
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
