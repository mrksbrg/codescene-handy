package com.codescene.handy.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.codescene.handy.data.Account
import com.codescene.handy.data.AuthManager
import com.codescene.handy.data.CodeSceneRepository
import com.codescene.handy.data.FixtureToolCaller
import com.codescene.handy.data.LoopbackReceiver
import com.codescene.handy.data.McpToolCaller
import com.codescene.handy.data.Project
import com.codescene.handy.data.ProjectReport
import com.codescene.handy.data.UnauthorizedException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
    data class Failed(val message: String) : Loadable<Nothing>
}

class AppViewModel(private val app: Application) : AndroidViewModel(app) {

    val auth = AuthManager(app)

    var isDemo by mutableStateOf(!auth.isSignedIn)
        private set
    private var repo = makeRepo()

    var projects by mutableStateOf<Loadable<List<Project>>>(Loadable.Loading)
        private set
    var report by mutableStateOf<Loadable<ProjectReport>?>(null)
        private set
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var switchingTo by mutableStateOf<Long?>(null)
        private set
    var authMessage by mutableStateOf<String?>(null)
        private set
    var signingIn by mutableStateOf(false)
        private set

    init {
        loadProjects()
    }

    private fun makeRepo() = CodeSceneRepository(
        if (isDemo) FixtureToolCaller(app) else McpToolCaller(tokenProvider = { force -> auth.accessToken(force) }),
    )

    fun loadProjects() {
        projects = Loadable.Loading
        if (!isDemo) loadAccounts()
        viewModelScope.launch {
            projects = runCatching { Loadable.Ready(repo.projects()) }
                .getOrElse { handleFailure(it) }
        }
    }

    private fun loadAccounts() {
        viewModelScope.launch {
            runCatching { repo.accounts() }
                .onSuccess { accounts = it }
                .onFailure { Log.w("CsMcp", "list_accounts failed", it) }
        }
    }

    /** Switches the CodeScene account the MCP reads, then reloads the projects of that account. */
    fun switchAccount(account: Account) {
        if (account.current || switchingTo != null) return
        switchingTo = account.id
        authMessage = null
        viewModelScope.launch {
            runCatching {
                val result = repo.switchAccount(account.id)
                if (!result.switched) error(result.message ?: "Couldn't switch to ${account.name}")
                // The account is bound to the grant; refresh so the next calls carry it.
                auth.accessToken(forceRefresh = true)
            }.onSuccess {
                loadProjects()
            }.onFailure {
                Log.w("CsMcp", "switch_account failed", it)
                authMessage = it.message ?: it.toString()
            }
            switchingTo = null
        }
    }

    fun open(project: Project) {
        report = Loadable.Loading
        viewModelScope.launch {
            report = runCatching { Loadable.Ready(repo.report(project)) }
                .getOrElse { handleFailure(it) }
        }
    }

    fun close() {
        report = null
    }

    private var signInJob: Job? = null

    /**
     * Starts a loopback receiver on 127.0.0.1, waits for the browser redirect in the background,
     * and returns the authorization URL to open in a browser tab.
     */
    fun beginSignIn(): Uri {
        signInJob?.cancel()
        authMessage = null
        signingIn = true
        val receiver = LoopbackReceiver()
        val url = auth.authorizationUrl(receiver.redirectUri)
        signInJob = viewModelScope.launch {
            try {
                auth.completeSignIn(receiver.await())
                switchMode(demo = false)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("CsAuth", "Sign-in failed", e)
                authMessage = e.message ?: e.toString()
            } finally {
                receiver.close()
                signingIn = false
            }
        }
        // Closing the socket unblocks accept() when the job is cancelled (e.g. a second sign-in attempt).
        signInJob?.invokeOnCompletion { receiver.close() }
        return url
    }

    fun signOut() {
        auth.signOut()
        switchMode(demo = true)
    }

    private fun switchMode(demo: Boolean) {
        isDemo = demo
        accounts = emptyList()
        repo = makeRepo()
        report = null
        loadProjects()
    }

    private fun handleFailure(t: Throwable): Loadable.Failed {
        Log.w("CsMcp", "Request failed", t)
        if (t is UnauthorizedException) {
            auth.signOut()
            authMessage = "Your CodeScene session expired. Sign in again."
            isDemo = true
            repo = makeRepo()
        }
        return Loadable.Failed(t.message ?: t.toString())
    }
}
