package com.example.geckobrowser.data

/** One visited page (one row per URL: last visit time and how many times it was visited). */
data class HistoryEntry(
    val id: Long,
    val url: String,
    val title: String,
    val visitedAt: Long,
    val visitCount: Int,
)

data class Bookmark(
    val id: Long,
    val url: String,
    val title: String,
    val createdAt: Long,
)

/** A tab as stored between app launches (private tabs are never stored). */
data class SavedTab(
    val url: String,
    val title: String,
    val selected: Boolean,
)
