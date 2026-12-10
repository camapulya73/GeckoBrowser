package com.example.geckobrowser

import android.app.Application
import android.content.pm.ApplicationInfo
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

class BrowserApp : Application() {

    /**
     * One GeckoRuntime per app. Created lazily on first use (from the main process),
     * because Android also instantiates Application in Gecko's child processes.
     * Engine-wide settings (tracking protection, extensions, ...) will be configured here later.
     */
    val runtime: GeckoRuntime by lazy {
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val settings = GeckoRuntimeSettings.Builder()
            .remoteDebuggingEnabled(debuggable)
            .consoleOutput(debuggable) // extension console.log -> logcat (debug builds only)
            .build()
        GeckoRuntime.create(this, settings)
    }
}
