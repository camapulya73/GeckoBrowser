package com.example.geckobrowser.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/** Compose wrapper around the classic GeckoView widget. Shows whichever session it is given. */
@Composable
fun GeckoViewHost(session: GeckoSession, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context -> GeckoView(context) },
        update = { view ->
            if (view.session != session) {
                view.releaseSession()
                view.setSession(session)
            }
        },
        onRelease = { view -> view.releaseSession() },
    )
}
