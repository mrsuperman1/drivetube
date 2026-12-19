package com.mrphuc.drivetube.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.mrphuc.drivetube.data.Http
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

/**
 * Downloads and caches YouTube thumbnails, serving them as content:// files so Android Auto
 * (which only loads local/content artwork) can show cover images.
 * Only proxies YouTube image hosts.
 */
class ArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        Thread { pruneCache() }.start()
        return true
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val url = uri.getQueryParameter("u") ?: throw FileNotFoundException("no url")
        val host = Uri.parse(url).host.orEmpty()
        if (ALLOWED_HOSTS.none { host == it || host.endsWith(".$it") }) {
            throw FileNotFoundException("host not allowed: $host")
        }

        val file = File(cacheDir(), sha1(url) + ".img")
        if (!file.exists()) {
            val tmp = File(file.path + ".tmp")
            try {
                Http.client.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { resp ->
                    val body = resp.body
                    if (!resp.isSuccessful || body == null) throw FileNotFoundException("HTTP ${resp.code}")
                    tmp.outputStream().use { body.byteStream().copyTo(it) }
                }
                tmp.renameTo(file)
            } catch (e: Exception) {
                tmp.delete()
                throw FileNotFoundException(e.message)
            }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    private fun cacheDir() = File(context!!.cacheDir, "art").apply { mkdirs() }

    private fun pruneCache() {
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        cacheDir().listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1")
        .digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        val ALLOWED_HOSTS = listOf("ytimg.com", "ggpht.com", "googleusercontent.com")
    }
}
