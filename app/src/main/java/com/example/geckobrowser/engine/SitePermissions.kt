package com.example.geckobrowser.engine

/**
 * Remembers the user's answer to site permission questions until the app process ends,
 * so a page that asks repeatedly is not asked again.
 */
object SitePermissions {
    private val decisions = mutableMapOf<String, Boolean>()

    private fun key(host: String, kind: Int) = "$host|$kind"

    fun get(host: String, kind: Int): Boolean? = decisions[key(host, kind)]

    fun remember(host: String, kind: Int, allowed: Boolean) {
        decisions[key(host, kind)] = allowed
    }

    /** Forget all remembered answers ("Clear browsing data" -> site permissions). */
    fun clear() {
        decisions.clear()
    }
}
