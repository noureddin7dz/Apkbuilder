package com.example.apkhub

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class HubViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).appDao()

    val apps = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** null = لا يوجد تحميل، -1 = جارٍ دون نسبة، 0..100 = النسبة */
    val progress = MutableStateFlow<Int?>(null)
    val message = MutableStateFlow<String?>(null)

    fun clearMessage() { message.value = null }

    fun addFromUrl(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("http")) {
            message.value = "الرابط غير صالح"
            return
        }
        viewModelScope.launch {
            val dest = File(ApkTools.apksDir(getApplication()), "dl_${System.currentTimeMillis()}.apk")
            progress.value = -1
            try {
                ApkTools.download(clean, dest) { progress.value = it }
                register(dest, clean)
            } catch (e: Exception) {
                dest.delete()
                message.value = "فشل التحميل: ${e.message}"
            } finally {
                progress.value = null
            }
        }
    }

    fun addFromUri(uri: Uri) {
        viewModelScope.launch {
            val dest = File(ApkTools.apksDir(getApplication()), "import_${System.currentTimeMillis()}.apk")
            progress.value = -1
            try {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
                        dest.outputStream().use { input.copyTo(it) }
                    }
                }
                register(dest, null)
            } catch (e: Exception) {
                dest.delete()
                message.value = "فشل الاستيراد: ${e.message}"
            } finally {
                progress.value = null
            }
        }
    }

    private suspend fun register(file: File, sourceUrl: String?) {
        val info = ApkTools.readInfo(getApplication(), file)
        if (info == null) {
            file.delete()
            message.value = "الملف ليس APK صالحًا"
            return
        }
        dao.insert(
            AppEntry(
                name = info.name,
                packageName = info.packageName,
                versionName = info.versionName,
                versionCode = info.versionCode,
                filePath = file.absolutePath,
                sourceUrl = sourceUrl
            )
        )
        message.value = "تمت إضافة ${info.name}"
    }

    fun delete(entry: AppEntry) {
        viewModelScope.launch {
            File(entry.filePath).delete()
            dao.delete(entry)
        }
    }
}
