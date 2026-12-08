package com.example.geckobrowser.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.io.InputStream
import java.util.concurrent.Executors

/** Saves files that GeckoView hands over as downloads into the public Downloads folder. */
object Downloader {
    private val executor = Executors.newCachedThreadPool()
    private val main = Handler(Looper.getMainLooper())

    fun save(context: Context, response: WebResponse) {
        val appContext = context.applicationContext
        val body = response.body
        if (body == null) {
            toast(appContext, "Download failed")
            return
        }
        val headers = response.headers
        val name = fileName(response.uri, headers)
        val mime = headerValue(headers, "content-type")
            ?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() }
            ?: "application/octet-stream"

        toast(appContext, "Downloading $name")
        executor.execute {
            try {
                body.use { input -> saveToDownloads(appContext, name, mime, input) }
                toast(appContext, "Saved to Downloads: $name")
            } catch (e: Exception) {
                toast(appContext, "Download failed: $name")
            }
        }
    }

    private fun saveToDownloads(context: Context, name: String, mime: String, input: InputStream) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create the file")
            try {
                resolver.openOutputStream(uri)?.use { out -> input.copyTo(out) }
                    ?: error("Could not open the file")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            // Android 8/9: app-specific Downloads folder (no storage permission needed)
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: error("No storage available")
            dir.mkdirs()
            var target = File(dir, name)
            var n = 1
            while (target.exists()) {
                target = File(dir, "${name.substringBeforeLast('.', name)} ($n)" +
                    (if (name.contains('.')) "." + name.substringAfterLast('.') else ""))
                n++
            }
            target.outputStream().use { out -> input.copyTo(out) }
        }
    }

    private fun headerValue(headers: Map<String, String>, name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private fun fileName(uri: String, headers: Map<String, String>): String {
        val disposition = headerValue(headers, "content-disposition")
        val fromHeader = disposition?.let {
            Regex("""filename\*?=(?:UTF-8'')?"?([^";]+)"?""", RegexOption.IGNORE_CASE)
                .find(it)?.groupValues?.get(1)
        }
        val raw = fromHeader ?: Uri.parse(uri).lastPathSegment ?: "download"
        return Uri.decode(raw).replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "download" }
    }

    private fun toast(context: Context, text: String) {
        main.post { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    }
}
