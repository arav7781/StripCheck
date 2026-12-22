package com.stripcheck.app.data.alerts

import com.stripcheck.app.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest

/** Where monthly updates come from: a folder with index.json and one file per list, made by build_db.py. */
class DataSource(private val http: OkHttpClient, baseUrl: String = BuildConfig.FEED_URL) {
    private val base = baseUrl.trimEnd('/')

    fun index(): FeedIndex = AppJson.decodeFromString(String(get("index.json")))

    /** Throws when the file does not match the hash in the index. */
    fun alert(entry: FeedIndex.Entry): AlertFile {
        val body = get(entry.file)
        if (sha256(body) != entry.sha256.lowercase()) throw IOException("${entry.file} does not match its sha256")
        return AppJson.decodeFromString<AlertFile>(String(body))
    }

    private fun get(name: String): ByteArray =
        http.newCall(Request.Builder().url("$base/$name").build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("$name: HTTP ${response.code}")
            response.body.bytes()
        }

    companion object {
        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
