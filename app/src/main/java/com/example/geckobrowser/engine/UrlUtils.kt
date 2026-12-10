package com.example.geckobrowser.engine

import android.net.Uri

/** Local start page served from app assets (GeckoView maps assets to resource://android/assets/). */
const val START_PAGE = "resource://android/assets/start.html"

private const val SEARCH_URL = "https://duckduckgo.com/?q="

/** Turns whatever the user typed into a loadable URL: address or web search. */
fun resolveInput(raw: String): String {
    val s = raw.trim()
    return when {
        s.isEmpty() -> START_PAGE
        s.startsWith("http://") || s.startsWith("https://") || s.startsWith("about:") ||
            s.startsWith("resource://") || s.startsWith("data:") -> s
        !s.contains(' ') && (s.contains('.') || s.startsWith("localhost")) -> "https://$s"
        else -> SEARCH_URL + Uri.encode(s)
    }
}

fun isInternalPage(url: String): Boolean =
    url.isEmpty() || url.startsWith("resource://") || url == "about:blank"

/** Short form shown in the address bar when it is not being edited. */
fun displayUrl(url: String): String =
    if (isInternalPage(url)) ""
    else url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')

/** Text placed into the address bar when the user starts editing. */
fun editableUrl(url: String): String = if (isInternalPage(url)) "" else url

/** Only real web pages are stored in history and bookmarks. */
fun isWebUrl(url: String): Boolean = url.startsWith("http://") || url.startsWith("https://")

/** Host part of a URL ("" if there is none). */
fun siteHost(url: String): String = Uri.parse(url).host.orEmpty()
