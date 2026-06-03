package com.linbo.androidassistant.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

object TermuxInstaller {
    private const val PREFS = "termux_installer"
    private const val KEY_DOWNLOAD_ID = "download_id"
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val GITHUB_LATEST_API = "https://api.github.com/repos/termux/termux-app/releases/latest"
    private const val FDROID_DIRECT_APK = "https://f-droid.org/repo/com.termux_118.apk"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun openOrInstall(context: Context) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(TermuxBridge.TERMUX_PACKAGE)
        if (launchIntent != null) {
            context.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }

        Toast.makeText(context, "正在获取 Termux 安装包...", Toast.LENGTH_SHORT).show()
        thread(name = "termux-installer", start = true) {
            val downloadUrl = resolveLatestGithubApkUrl() ?: FDROID_DIRECT_APK
            val downloadId = enqueueApkDownload(context.applicationContext, downloadUrl)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_DOWNLOAD_ID, downloadId)
                .apply()
        }
    }

    fun handleDownloadComplete(context: Context, downloadId: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val expectedId = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        if (expectedId != downloadId) {
            return
        }

        val downloadManager = context.getSystemService(DownloadManager::class.java)
        val apkUri = downloadManager.getUriForDownloadedFile(downloadId)
        if (apkUri == null) {
            Toast.makeText(context, "Termux 下载失败，请检查网络后重试", Toast.LENGTH_LONG).show()
            prefs.edit().remove(KEY_DOWNLOAD_ID).apply()
            return
        }

        prefs.edit().remove(KEY_DOWNLOAD_ID).apply()
        Toast.makeText(context, "Termux 下载完成，正在打开安装器", Toast.LENGTH_SHORT).show()
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(apkUri, APK_MIME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    private fun resolveLatestGithubApkUrl(): String? {
        return runCatching {
            val request = Request.Builder()
                .url(GITHUB_LATEST_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AndroidAssistant-TermuxInstaller")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@runCatching null
                }
                val body = response.body?.string().orEmpty()
                val assets = JSONObject(body).optJSONArray("assets") ?: return@runCatching null
                val candidates = buildList {
                    for (index in 0 until assets.length()) {
                        val asset = assets.optJSONObject(index) ?: continue
                        val name = asset.optString("name")
                        val url = asset.optString("browser_download_url")
                        if (name.endsWith(".apk") && url.isNotBlank()) {
                            add(name to url)
                        }
                    }
                }

                candidates.firstOrNull { (name, _) ->
                    name.contains("universal", ignoreCase = true) &&
                        name.contains("github", ignoreCase = true)
                }?.second
                    ?: candidates.firstOrNull { (name, _) -> name.contains("universal", ignoreCase = true) }?.second
                    ?: candidates.firstOrNull()?.second
            }
        }.getOrNull()
    }

    private fun enqueueApkDownload(context: Context, url: String): Long {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("Termux 最新版安装包")
            .setDescription("下载完成后会自动打开 Android 安装器")
            .setMimeType(APK_MIME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Termux-latest.apk")
            .addRequestHeader("User-Agent", "AndroidAssistant-TermuxInstaller")

        val downloadManager = context.getSystemService(DownloadManager::class.java)
        return downloadManager.enqueue(request)
    }
}

class TermuxDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
            return
        }
        val downloadId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (downloadId >= 0) {
            TermuxInstaller.handleDownloadComplete(context.applicationContext, downloadId)
        }
    }
}
