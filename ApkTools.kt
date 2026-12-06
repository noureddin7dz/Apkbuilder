package com.example.apkhub

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

data class ApkInfo(
    val name: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long
)

object ApkTools {
    private val client = OkHttpClient()

    fun apksDir(context: Context): File =
        File(context.getExternalFilesDir(null), "apks").apply { mkdirs() }

    /** يقرأ بيانات ملف APK (الاسم، الحزمة، الإصدار). يعيد null إن كان الملف غير صالح. */
    @Suppress("DEPRECATION")
    fun readInfo(context: Context, file: File): ApkInfo? {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(file.absolutePath, 0) ?: return null
        val appInfo = info.applicationInfo ?: return null
        appInfo.sourceDir = file.absolutePath
        appInfo.publicSourceDir = file.absolutePath
        return ApkInfo(
            name = pm.getApplicationLabel(appInfo).toString(),
            packageName = info.packageName,
            versionName = info.versionName ?: "?",
            versionCode = PackageInfoCompat.getLongVersionCode(info)
        )
    }

    /** رمز إصدار التطبيق المثبّت على الجهاز، أو null إن لم يكن مثبّتًا. */
    @Suppress("DEPRECATION")
    fun installedVersionCode(context: Context, packageName: String): Long? =
        try {
            PackageInfoCompat.getLongVersionCode(
                context.packageManager.getPackageInfo(packageName, 0)
            )
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }

    suspend fun download(url: String, dest: File, onProgress: (Int) -> Unit) =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("رد فارغ")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    dest.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var done = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress((done * 100 / total).toInt())
                        }
                    }
                }
            }
        }

    fun install(context: Context, file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            // يفتح صفحة السماح بالتثبيت من هذا التطبيق
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun open(context: Context, packageName: String) {
        context.packageManager.getLaunchIntentForPackage(packageName)?.let {
            context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
