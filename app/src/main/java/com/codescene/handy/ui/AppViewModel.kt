package com.codescene.handy.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.codescene.handy.data.AuthManager
import com.codescene.handy.data.CodeSceneRepository
import com.codescene.handy.data.FixtureToolCaller
import com.codescene.handy.data.McpToolCaller
import com.codescene.handy.data.Project
import com.codescene.handy.data.ProjectReport
import com.codescene.handy.data.UnauthorizedException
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
        viewModelScope.launch {
            projects = runCatching { Loadable.Ready(repo.projects()) }
                .getOrElse { handleFailure(it) }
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

    /** Returns the authorization URL to open in a browser tab. */
    fun beginSignIn(useHttpsRedirect: Boolean): Uri {
        authMessage = null
        signingIn = true
        return auth.startSignIn(useHttpsRedirect)
    }

    fun completeSignIn(redirect: Uri) {
        viewModelScope.launch {
            runCatching { auth.completeSignIn(redirect) }
                .onSuccess { switchMode(demo = false) }
                .onFailure {
                    Log.w("CsAuth", "Sign-in failed", it)
                    authMessage = it.message ?: it.toString()
                }
            signingIn = false
        }
    }

    fun signOut() {
        auth.signOut()
        switchMode(demo = true)
    }

    private fun switchMode(demo: Boolean) {
        isDemo = demo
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
