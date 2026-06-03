package com.linbo.androidassistant.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.linbo.androidassistant.model.HelpDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object HelpDocumentExporter {
    suspend fun exportToDownloads(
        context: Context,
        document: HelpDocument,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, document.fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/markdown")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Linodx")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法创建下载文件。")
                resolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                    writer.write(document.body)
                } ?: error("无法写入下载文件。")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "已导出到下载目录 /Download/Linodx/${document.fileName}"
            } else {
                val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(downloads, "Linodx")
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    error("无法创建下载目录。")
                }
                val targetFile = File(targetDir, document.fileName)
                targetFile.writeText(document.body, Charsets.UTF_8)
                "已导出到 ${targetFile.absolutePath}"
            }
        }
    }
}
