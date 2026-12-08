package com.example.geckobrowser.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSessionSettings

/**
 * One browser tab = one GeckoSession + observable state for Compose.
 * Delegate signatures can differ slightly between GeckoView versions;
 * if the compiler complains, use the IDE's "implement members" to see the exact shape.
 *
 * @param openImmediately false for tabs created by a page (window.open / target=_blank):
 *        in that case GeckoView itself opens the session and loads the URL.
 */
class TabState(
    val id: String,
    runtime: GeckoRuntime,
    initialUrl: String,
    val isPrivate: Boolean,
    openImmediately: Boolean = true,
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
    var isFullscreen by mutableStateOf(false)
        private set

    /** Dialog (alert/confirm/prompt) currently requested by the page, if any. */
    var pagePrompt by mutableStateOf<PagePrompt?>(null)
        private set

    /** File picker requested by the page (<input type="file">), if any. */
    var filePicker by mutableStateOf<FilePickerRequest?>(null)
        private set

    /** Set by the view model: a page asked for a new window. Returns the new tab or null to deny. */
    var onNewTabRequested: ((parent: TabState, uri: String) -> TabState?)? = null

    /** Set by the view model: the page called window.close(). */
    var onCloseRequested: ((TabState) -> Unit)? = null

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

            // target="_blank" links and window.open()
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                val child = onNewTabRequested?.invoke(this@TabState, uri) ?: return null
                return GeckoResult.fromValue(child.session)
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

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                isFullscreen = fullScreen
            }

            override fun onCloseRequest(session: GeckoSession) {
                onCloseRequested?.invoke(this@TabState)
            }
        }

        session.promptDelegate = object : PromptDelegate {
            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.AlertPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse>? {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                pagePrompt = PagePrompt.Alert(prompt.title.orEmpty(), prompt.message.orEmpty()) {
                    pagePrompt = null
                    result.complete(prompt.dismiss())
                }
                return result
            }

            // confirm()
            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.ButtonPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse>? {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                pagePrompt = PagePrompt.Confirm(prompt.title.orEmpty(), prompt.message.orEmpty()) { ok ->
                    pagePrompt = null
                    result.complete(
                        prompt.confirm(
                            if (ok) PromptDelegate.ButtonPrompt.Type.POSITIVE
                            else PromptDelegate.ButtonPrompt.Type.NEGATIVE
                        )
                    )
                }
                return result
            }

            // prompt()
            override fun onTextPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.TextPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse>? {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                pagePrompt = PagePrompt.Text(
                    prompt.title.orEmpty(),
                    prompt.message.orEmpty(),
                    prompt.defaultValue.orEmpty(),
                ) { value ->
                    pagePrompt = null
                    result.complete(if (value == null) prompt.dismiss() else prompt.confirm(value))
                }
                return result
            }

            // <select> dropdowns and menus
            override fun onChoicePrompt(
                session: GeckoSession,
                prompt: PromptDelegate.ChoicePrompt,
            ): GeckoResult<PromptDelegate.PromptResponse>? {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                val multiple = prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE
                pagePrompt = PagePrompt.Choice(
                    prompt.title.orEmpty(),
                    prompt.message.orEmpty(),
                    multiple,
                    flattenChoices(prompt.choices),
                ) { ids ->
                    pagePrompt = null
                    result.complete(
                        if (ids == null || (ids.isEmpty() && !multiple)) {
                            prompt.dismiss()
                        } else if (multiple) {
                            prompt.confirm(ids.toTypedArray())
                        } else {
                            prompt.confirm(ids.first())
                        }
                    )
                }
                return result
            }

            // <input type="file">
            override fun onFilePrompt(
                session: GeckoSession,
                prompt: PromptDelegate.FilePrompt,
            ): GeckoResult<PromptDelegate.PromptResponse>? {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                val multiple = prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE
                filePicker = FilePickerRequest(prompt.mimeTypes?.toList().orEmpty(), multiple) { context, uris ->
                    filePicker = null
                    result.complete(
                        when {
                            uris.isEmpty() -> prompt.dismiss()
                            multiple -> prompt.confirm(context, uris.toTypedArray())
                            else -> prompt.confirm(context, uris.first())
                        }
                    )
                }
                return result
            }

            // HTTP basic / digest authentication
            override fun onAuthPrompt(
                session: GeckoSession,
                prompt: PromptDelegate.AuthPrompt,
            ): GeckoResult<PromptDelegate.PromptResponse>? {
                val result = GeckoResult<PromptDelegate.PromptResponse>()
                val options = prompt.authOptions
                val onlyPassword =
                    (options.flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0
                pagePrompt = PagePrompt.Auth(
                    prompt.title.orEmpty(),
                    prompt.message.orEmpty(),
                    options.uri.orEmpty(),
                    onlyPassword,
                    options.username.orEmpty(),
                ) { credentials ->
                    pagePrompt = null
                    result.complete(
                        when {
                            credentials == null -> prompt.dismiss()
                            onlyPassword -> prompt.confirm(credentials.password)
                            else -> prompt.confirm(credentials.username, credentials.password)
                        }
                    )
                }
                return result
            }
        }

        if (openImmediately) {
            session.open(runtime)
            session.loadUri(initialUrl)
        }
    }

    fun load(input: String) = session.loadUri(resolveInput(input))

    fun close() = session.close()
}

/** Turns GeckoView's nested choice tree (groups of options) into a flat list for the dialog. */
private fun flattenChoices(
    choices: Array<PromptDelegate.ChoicePrompt.Choice>,
    depth: Int = 0,
): List<ChoiceItem> = choices.flatMap { choice ->
    val children = choice.items
    if (children != null) {
        listOf(ChoiceItem(choice.id, choice.label, isHeader = true, depth = depth)) +
            flattenChoices(children, depth + 1)
    } else {
        listOf(
            ChoiceItem(
                id = choice.id,
                label = choice.label,
                disabled = choice.disabled,
                selected = choice.selected,
                separator = choice.separator,
                depth = depth,
            )
        )
    }
}
