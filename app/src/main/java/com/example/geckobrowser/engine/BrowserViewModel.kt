package com.example.geckobrowser.engine

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.example.geckobrowser.BrowserApp
import java.util.UUID

/** Holds the tab list. Survives configuration changes, owns the lifetime of every GeckoSession. */
class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    private val runtime get() = getApplication<BrowserApp>().runtime

    val tabs = mutableStateListOf<TabState>()

    var selectedId by mutableStateOf<String?>(null)
        private set

    val selectedTab: TabState
        get() = tabs.firstOrNull { it.id == selectedId } ?: tabs.first()

    init {
        newTab()
    }

    fun newTab(url: String = START_PAGE, private: Boolean = false): TabState {
        val tab = TabState(UUID.randomUUID().toString(), runtime, url, private)
        register(tab)
        tabs.add(tab)
        selectedId = tab.id
        return tab
    }

    /** Hooks a tab up to requests it can make about the tab list (new window, close). */
    private fun register(tab: TabState) {
        tab.onNewTabRequested = { parent, uri -> openChildTab(parent, uri) }
        tab.onCloseRequested = { closeTab(it) }
        tab.onDownloadRequested = { response -> Downloader.save(getApplication(), response) }
    }

    /**
     * A page asked for a new window. The session is created closed: GeckoView opens it itself
     * and loads the requested URL into it.
     */
    private fun openChildTab(parent: TabState, uri: String): TabState {
        val child = TabState(
            id = UUID.randomUUID().toString(),
            runtime = runtime,
            initialUrl = uri,
            isPrivate = parent.isPrivate,
            openImmediately = false,
        )
        register(child)
        val parentIndex = tabs.indexOf(parent)
        if (parentIndex >= 0) tabs.add(parentIndex + 1, child) else tabs.add(child)
        selectedId = child.id
        return child
    }

    fun selectTab(id: String) {
        selectedId = id
    }

    fun closeTab(tab: TabState) {
        val index = tabs.indexOf(tab)
        if (index < 0) return
        tab.close()
        tabs.removeAt(index)
        when {
            tabs.isEmpty() -> newTab()
            selectedId == tab.id -> selectedId = tabs[index.coerceAtMost(tabs.lastIndex)].id
        }
    }

    /** A link opened from another app: reuse the untouched start tab, otherwise open a new one. */
    fun openExternal(url: String) {
        val current = selectedTab
        if (current.url == START_PAGE && !current.isPrivate) current.load(url) else newTab(url)
    }

    override fun onCleared() {
        tabs.forEach { it.close() }
        tabs.clear()
    }
}
