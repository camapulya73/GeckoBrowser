package com.example.geckobrowser.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.unit.dp
import com.example.geckobrowser.engine.BrowserViewModel
import com.example.geckobrowser.engine.START_PAGE
import com.example.geckobrowser.engine.TabState
import com.example.geckobrowser.engine.displayUrl

@Composable
fun BrowserScreen(viewModel: BrowserViewModel) {
    var showTabs by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val tab = viewModel.selectedTab

    FullscreenEffect(tab.isFullscreen)

    // The handler declared last has the highest priority.
    BackHandler(enabled = !showTabs && tab.canGoBack) { tab.session.goBack() }
    BackHandler(enabled = showTabs) { showTabs = false }
    BackHandler(enabled = tab.isFullscreen) { tab.session.exitFullScreen() }

    if (showTabs) {
        TabSwitcher(
            tabs = viewModel.tabs,
            selectedId = viewModel.selectedId,
            onSelect = { viewModel.selectTab(it.id); showTabs = false },
            onClose = viewModel::closeTab,
            onNewTab = { viewModel.newTab(); showTabs = false },
            onNewPrivateTab = { viewModel.newTab(private = true); showTabs = false },
            onDone = { showTabs = false },
        )
    } else {
        Scaffold(
            bottomBar = {
                if (!tab.isFullscreen) {
                    BottomBar(
                        tab = tab,
                        tabCount = viewModel.tabs.size,
                        onSubmit = { tab.load(it) },
                        onTabs = { showTabs = true },
                        onMenu = { showMenu = true },
                    )
                }
            },
        ) { padding ->
            GeckoViewHost(
                session = tab.session,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            )
        }
    }

    // Dialogs (alert / confirm / prompt) requested by the page in the current tab
    tab.pagePrompt?.let { prompt ->
        PagePromptDialog(prompt = prompt, host = displayUrl(tab.url).substringBefore('/'))
    }

    tab.filePicker?.let { FilePickerHost(it) }
    tab.androidPermissionRequest?.let { AndroidPermissionHost(it) }

    if (showMenu) {
        MenuSheet(
            isLoading = tab.isLoading,
            onDismiss = { showMenu = false },
            onNewTab = { viewModel.newTab() },
            onNewPrivateTab = { viewModel.newTab(private = true) },
            onHome = { tab.session.loadUri(START_PAGE) },
            onReload = { if (tab.isLoading) tab.session.stop() else tab.session.reload() },
        )
    }
}

@Composable
private fun BottomBar(
    tab: TabState,
    tabCount: Int,
    onSubmit: (String) -> Unit,
    onTabs: () -> Unit,
    onMenu: () -> Unit,
) {
    Surface(
        tonalElevation = 3.dp,
        color = if (tab.isPrivate) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.imePadding().navigationBarsPadding()) {
            if (tab.progress in 1..99) {
                LinearProgressIndicator(
                    progress = { tab.progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                )
            } else {
                Spacer(Modifier.height(2.dp))
            }

            AddressBar(url = tab.url, isPrivate = tab.isPrivate, onSubmit = onSubmit)

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { tab.session.goBack() }, enabled = tab.canGoBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                IconButton(onClick = { tab.session.goForward() }, enabled = tab.canGoForward) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                }
                IconButton(onClick = { if (tab.isLoading) tab.session.stop() else tab.session.reload() }) {
                    Icon(
                        imageVector = if (tab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                        contentDescription = if (tab.isLoading) "Stop" else "Reload",
                    )
                }
                IconButton(onClick = onTabs) {
                    TabCounter(count = tabCount)
                }
                IconButton(onClick = onMenu) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                }
            }
        }
    }
}

@Composable
private fun TabCounter(count: Int) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Hides the system bars while a page (e.g. a video) is in fullscreen mode. */
@Composable
private fun FullscreenEffect(fullscreen: Boolean) {
    val view = LocalView.current
    DisposableEffect(fullscreen) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (fullscreen) {
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
