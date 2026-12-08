package com.example.geckobrowser.data

import android.content.ContentValues

/** All blocking database work. Call it from a background thread. */
class BrowserRepository(private val helper: BrowserDatabase) {

    // ---------- history ----------

    fun recordVisit(url: String, title: String, now: Long = System.currentTimeMillis()) {
        val db = helper.writableDatabase
        val safeTitle = title.ifBlank { url }
        db.beginTransaction()
        try {
            val update = db.compileStatement(
                "UPDATE history SET title = ?, visited_at = ?, visit_count = visit_count + 1 WHERE url = ?"
            )
            update.bindString(1, safeTitle)
            update.bindLong(2, now)
            update.bindString(3, url)
            if (update.executeUpdateDelete() == 0) {
                val values = ContentValues().apply {
                    put("url", url)
                    put("title", safeTitle)
                    put("visited_at", now)
                    put("visit_count", 1)
                }
                db.insert("history", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** The page title often arrives after the page finished loading: fix it for an existing entry. */
    fun updateHistoryTitle(url: String, title: String) {
        if (title.isBlank()) return
        val values = ContentValues().apply { put("title", title) }
        helper.writableDatabase.update("history", values, "url = ?", arrayOf(url))
    }

    fun history(query: String, limit: Int = 500): List<HistoryEntry> {
        val like = "%${query.trim()}%"
        val selection = if (query.isBlank()) null else "url LIKE ? OR title LIKE ?"
        val args = if (query.isBlank()) null else arrayOf(like, like)
        val out = ArrayList<HistoryEntry>()
        helper.readableDatabase.query(
            "history", null, selection, args, null, null, "visited_at DESC", limit.toString()
        ).use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iUrl = c.getColumnIndexOrThrow("url")
            val iTitle = c.getColumnIndexOrThrow("title")
            val iVisited = c.getColumnIndexOrThrow("visited_at")
            val iCount = c.getColumnIndexOrThrow("visit_count")
            while (c.moveToNext()) {
                out.add(
                    HistoryEntry(
                        id = c.getLong(iId),
                        url = c.getString(iUrl),
                        title = c.getString(iTitle),
                        visitedAt = c.getLong(iVisited),
                        visitCount = c.getInt(iCount),
                    )
                )
            }
        }
        return out
    }

    fun deleteHistoryEntry(id: Long) {
        helper.writableDatabase.delete("history", "id = ?", arrayOf(id.toString()))
    }

    fun clearHistory() {
        helper.writableDatabase.delete("history", null, null)
    }

    // ---------- bookmarks ----------

    fun bookmarks(): List<Bookmark> {
        val out = ArrayList<Bookmark>()
        helper.readableDatabase.query(
            "bookmarks", null, null, null, null, null, "created_at DESC"
        ).use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iUrl = c.getColumnIndexOrThrow("url")
            val iTitle = c.getColumnIndexOrThrow("title")
            val iCreated = c.getColumnIndexOrThrow("created_at")
            while (c.moveToNext()) {
                out.add(Bookmark(c.getLong(iId), c.getString(iUrl), c.getString(iTitle), c.getLong(iCreated)))
            }
        }
        return out
    }

    fun addBookmark(url: String, title: String, now: Long = System.currentTimeMillis()) {
        val values = ContentValues().apply {
            put("url", url)
            put("title", title.ifBlank { url })
            put("created_at", now)
        }
        helper.writableDatabase.insertWithOnConflict("bookmarks", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun removeBookmark(url: String) {
        helper.writableDatabase.delete("bookmarks", "url = ?", arrayOf(url))
    }

    fun removeBookmarkById(id: Long) {
        helper.writableDatabase.delete("bookmarks", "id = ?", arrayOf(id.toString()))
    }

    // ---------- open tabs ----------

    fun saveTabs(tabs: List<SavedTab>) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("tabs", null, null)
            tabs.forEachIndexed { index, tab ->
                val values = ContentValues().apply {
                    put("position", index)
                    put("url", tab.url)
                    put("title", tab.title)
                    put("selected", if (tab.selected) 1 else 0)
                }
                db.insert("tabs", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadTabs(): List<SavedTab> {
        val out = ArrayList<SavedTab>()
        helper.readableDatabase.query(
            "tabs", null, null, null, null, null, "position ASC"
        ).use { c ->
            val iUrl = c.getColumnIndexOrThrow("url")
            val iTitle = c.getColumnIndexOrThrow("title")
            val iSelected = c.getColumnIndexOrThrow("selected")
            while (c.moveToNext()) {
                out.add(SavedTab(c.getString(iUrl), c.getString(iTitle), c.getInt(iSelected) == 1))
            }
        }
        return out
    }
}
