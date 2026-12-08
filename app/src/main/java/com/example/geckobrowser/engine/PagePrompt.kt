package com.example.geckobrowser.engine

/** A dialog requested by a web page (alert / confirm / prompt). The UI shows it and calls the callback. */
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
}
