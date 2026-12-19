package com.okezuka.reader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.okezuka.reader.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val versionName: String, val versionCode: Int, val notes: String, val apkUrl: String, val sizeBytes: Long)

/**
 * Self-update from the GitHub Releases of [BuildConfig.UPDATE_REPO].
 * Release assets are named readly-<abi>-<versionCode>.apk (and readly-universal-<versionCode>.apk).
 */
object Updater {
    private val assetRegex = Regex("""readly-([a-z0-9_-]+?)-(\d+)\.apk""")

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val c = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest").openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Readly/${BuildConfig.VERSION_NAME}")
        c.connectTimeout = 10000; c.readTimeout = 15000
        try {
            if (c.responseCode == 404) return@withContext null // no releases yet
            if (c.responseCode != 200) throw IllegalStateException("GitHub error ${c.responseCode}")
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val assets = o.optJSONArray("assets") ?: return@withContext null
            val abis = Build.SUPPORTED_ABIS.toList() + "universal"
            var best: Triple<Int, Int, JSONObject>? = null // (abiRank, code, asset)
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val m = assetRegex.matchEntire(a.optString("name")) ?: continue
                val rank = abis.indexOf(m.groupValues[1]).takeIf { it >= 0 } ?: continue
                val code = m.groupValues[2].toInt()
                if (best == null || rank < best.first) best = Triple(rank, code, a)
            }
            val (_, code, asset) = best ?: return@withContext null
            if (code <= BuildConfig.VERSION_CODE) return@withContext null
            UpdateInfo(o.optString("tag_name").removePrefix("v"), code, o.optString("body"), asset.getString("browser_download_url"), asset.optLong("size"))
        } finally { c.disconnect() }
    }

    suspend fun download(ctx: Context, info: UpdateInfo, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "readly-${info.versionCode}.apk")
        var url = info.apkUrl
        repeat(6) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "Readly/${BuildConfig.VERSION_NAME}")
            c.connectTimeout = 15000; c.readTimeout = 60000
            val code = c.responseCode
            if (code in 300..399) { url = URL(URL(url), c.getHeaderField("Location")).toString(); c.disconnect(); return@repeat }
            if (code != 200) throw IllegalStateException("Download failed ($code)")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024); var done = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
            return@withContext out
        }
        throw IllegalStateException("Too many redirects")
    }

    /** True if Android already lets Readly install updates; otherwise the user must allow it once. */
    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // check at most every 12 hours on launch
    fun dueForCheck(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences("okezuka", Context.MODE_PRIVATE)
        val last = p.getLong("lastUpdateCheck", 0)
        val now = System.currentTimeMillis()
        if (now - last < 12 * 3600_000L) return false
        p.edit().putLong("lastUpdateCheck", now).apply(); return true
    }
    fun skipped(ctx: Context) = ctx.getSharedPreferences("okezuka", Context.MODE_PRIVATE).getInt("skipVersion", 0)
    fun skip(ctx: Context, code: Int) = ctx.getSharedPreferences("okezuka", Context.MODE_PRIVATE).edit().putInt("skipVersion", code).apply()
}
