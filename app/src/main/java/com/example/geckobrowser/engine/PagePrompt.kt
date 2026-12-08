package com.example.geckobrowser.engine

import android.content.Context
import android.net.Uri

/** A dialog requested by a web page (alert / confirm / prompt / select / login). The UI shows it and calls the callback. */
sealed interface PagePrompt {
    val title: String
    val message: String

    class Alert(
        override val title: String,
        override val message: String,
        val onDone: () -> Unit,
    ) : PagePrompt

    class Confirm(
        override val title: String,
        override val message: String,
        val onResult: (Boolean) -> Unit,
    ) : PagePrompt

    class Text(
        override val title: String,
        override val message: String,
        val defaultValue: String,
        val onResult: (String?) -> Unit,
    ) : PagePrompt

    /** <select> lists and menus. onResult gets the chosen ids, or null if cancelled. */
    class Choice(
        override val title: String,
        override val message: String,
        val multiple: Boolean,
        val items: List<ChoiceItem>,
        val onResult: (List<String>?) -> Unit,
    ) : PagePrompt

    /** A site asks to use something sensitive (location, camera, microphone, protected content). */
    class SitePermission(
        override val title: String,
        override val message: String,
        val host: String,
        val what: String,
        val onResult: (Boolean) -> Unit,
    ) : PagePrompt

    /** HTTP authentication (login + password requested by the server). */
    class Auth(
        override val title: String,
        override val message: String,
        val host: String,
        val onlyPassword: Boolean,
        val initialUsername: String,
        val onResult: (Credentials?) -> Unit,
    ) : PagePrompt
}

data class Credentials(val username: String, val password: String)

/** One row of a <select> list (flattened; groups become headers). */
data class ChoiceItem(
    val id: String,
    val label: String,
    val disabled: Boolean = false,
    val selected: Boolean = false,
    val separator: Boolean = false,
    val isHeader: Boolean = false,
    val depth: Int = 0,
)

/** <input type="file">: the UI opens the system file picker and returns the chosen URIs (empty = cancelled). */
class FilePickerRequest(
    val mimeTypes: List<String>,
    val multiple: Boolean,
    val onResult: (Context, List<Uri>) -> Unit,
)

/** Android runtime permissions (location, camera, mic) that the UI must request from the system. */
class AndroidPermissionRequest(
    val permissions: List<String>,
    val onResult: (Boolean) -> Unit,
)
