package com.example.geckobrowser.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings

/**
 * One browser tab = one GeckoSession + observable state for Compose.
 * Delegate signatures can differ slightly between GeckoView versions;
 * if the compiler complains, use the IDE's "implement members" to see the exact shape.
 */
class TabState(
    val id: String,
    runtime: GeckoRuntime,
    initialUrl: String,
    val isPrivate: Boolean,
) {
    val session: GeckoSession = GeckoSession(
        GeckoSessionSettings.Builder()
            .usePrivateMode(isPrivate)
            .build()
    )

    var url by mutableStateOf(initialUrl)
        private set
    var title by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(0)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var canGoForward by mutableStateOf(false)
        private set

    init {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean,
            ) {
                url?.let { this@TabState.url = it }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                this@TabState.canGoBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                this@TabState.canGoForward = canGoForward
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                isLoading = true
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                isLoading = false
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                this@TabState.progress = progress
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                this@TabState.title = title.orEmpty()
            }
        }

        session.open(runtime)
        session.loadUri(initialUrl)
    }

    fun load(input: String) = session.loadUri(resolveInput(input))

    fun close() = session.close()
}
