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
import com.codescene.handy.ui.screens.ProjectScreen
import com.codescene.handy.ui.screens.ProjectsScreen
import com.codescene.handy.ui.theme.CodeSceneTheme
import com.codescene.handy.ui.theme.Cs

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOAuthRedirect(intent)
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
                            onSignIn = { https -> openBrowser(vm.beginSignIn(https)) },
                            onSignOut = vm::signOut,
                            onRefresh = vm::loadProjects,
                        )
                    } else {
                        BackHandler { vm.close() }
                        ProjectScreen(report, vm.isDemo, onBack = vm::close)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthRedirect(intent)
    }

    private fun handleOAuthRedirect(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "codescene-handy" && uri.host == "oauth") {
            vm.completeSignIn(uri)
            intent.data = null
        }
    }

    private fun openBrowser(uri: android.net.Uri) {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, uri)
    }
}
