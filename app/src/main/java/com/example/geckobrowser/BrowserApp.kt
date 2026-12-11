package com.example.geckobrowser

import android.app.Application
import android.content.pm.ApplicationInfo
import com.example.geckobrowser.engine.PrivacySettings
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

class BrowserApp : Application() {

    /** Privacy settings, shared by the settings screen and the engine. */
    val privacy: PrivacySettings by lazy {
        PrivacySettings(this).also { it.onChanged = { applyPrivacy() } }
    }

    /**
     * One GeckoRuntime per app. Created lazily on first use (from the main process),
     * because Android also instantiates Application in Gecko's child processes.
     */
    private val runtimeHolder = lazy {
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val settings = GeckoRuntimeSettings.Builder()
            .remoteDebuggingEnabled(debuggable)
            .consoleOutput(debuggable) // extension console.log -> logcat (debug builds only)
            .build()
        GeckoRuntime.create(this, settings).also { privacy.apply(it) }
    }

    val runtime: GeckoRuntime get() = runtimeHolder.value

    private fun applyPrivacy() {
        if (runtimeHolder.isInitialized()) privacy.apply(runtimeHolder.value)
    }
}
