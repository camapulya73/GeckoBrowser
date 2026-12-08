package com.example.geckobrowser.engine

/**
 * Remembers the user's answer to site permission questions until the app process ends,
 * so a page that asks repeatedly is not asked again. Persistent per-site settings
 * will come with the settings stage.
 */
object SitePermissions {
    private val decisions = mutableMapOf<String, Boolean>()

    private fun key(host: String, kind: Int) = "$host|$kind"

    fun get(host: String, kind: Int): Boolean? = decisions[key(host, kind)]

    fun remember(host: String, kind: Int, allowed: Boolean) {
        decisions[key(host, kind)] = allowed
    }
}
