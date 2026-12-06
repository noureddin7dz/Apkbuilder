package com.example.apkhub

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.zip.ZipInputStream

class BuildViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).appDao()

    val logs = MutableStateFlow<List<String>>(emptyList())
    val running = MutableStateFlow(false)

    private fun log(line: String) { logs.value = logs.value + line }

    fun build(project: String) {
        if (running.value) return
        logs.value = emptyList()
        running.value = true
        val ctx = getApplication<Application>()

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cfg = GitHubSettings.load(ctx)
                    ?: error("اضبط حساب GitHub أولًا (تبويب المشاريع ← GitHub)")
                val gh = GitHubClient(cfg.token, cfg.owner)

                log("التحقق من المستودع…")
                val branch = gh.ensureRepo(project)

                // ملف الـ workflow يُرفع أخيرًا
                val files = ProjectStore.files(ctx, project).sortedBy { it.startsWith(".github") }
                files.forEachIndexed { i, path ->
                    log("رفع ${i + 1}/${files.size}: $path")
                    gh.putFile(project, path, ProjectStore.readBytes(ctx, project, path), branch)
                }

                val before = gh.latestRunId(project)
                log("تشغيل البناء…")
                var code = 0
                repeat(6) {
                    if (code != 204) {
                        code = gh.dispatch(project, branch)
                        if (code != 204) delay(3000) // قد يتأخر تسجيل الـ workflow لثوانٍ
                    }
                }
                if (code != 204) error("تعذّر تشغيل الـ workflow (رمز $code). تأكد أن التوكن يملك صلاحية workflow")

                var runId = 0L
                repeat(20) {
                    if (runId == 0L) {
                        delay(3000)
                        val id = gh.latestRunId(project)
                        if (id > before) runId = id
                    }
                }
                if (runId == 0L) error("لم يبدأ البناء")

                log("جارٍ البناء على GitHub…")
                val deadline = System.currentTimeMillis() + 20 * 60_000
                var run = gh.run(project, runId)
                while (run.getString("status") != "completed") {
                    if (System.currentTimeMillis() > deadline) error("انتهت مهلة البناء")
                    delay(8000)
                    run = gh.run(project, runId)
                }
                val runUrl = run.optString("html_url")
                if (run.optString("conclusion") != "success") {
                    error("فشل البناء. راجع السجل: $runUrl")
                }

                log("تحميل الـ APK…")
                val artifactId = gh.firstArtifactId(project, runId) ?: error("لا يوجد ملف ناتج")
                val zip = File(ctx.cacheDir, "artifact_$runId.zip")
                gh.downloadArtifact(project, artifactId, zip)

                val apk = File(ApkTools.apksDir(ctx), "build_${project}_${System.currentTimeMillis()}.apk")
                var found = false
                ZipInputStream(zip.inputStream()).use { zin ->
                    var entry = zin.nextEntry
                    while (entry != null) {
                        if (entry.name.endsWith(".apk")) {
                            apk.outputStream().use { zin.copyTo(it) }
                            found = true
                            break
                        }
                        entry = zin.nextEntry
                    }
                }
                zip.delete()
                if (!found) error("لم أجد APK داخل الملف الناتج")

                val info = ApkTools.readInfo(ctx, apk)
                if (info == null) {
                    apk.delete()
                    error("الـ APK الناتج غير صالح")
                }
                dao.insert(
                    AppEntry(
                        name = info.name,
                        packageName = info.packageName,
                        versionName = info.versionName,
                        versionCode = info.versionCode,
                        filePath = apk.absolutePath,
                        sourceUrl = runUrl
                    )
                )
                log("✓ تمت إضافة ${info.name} إلى تبويب التطبيقات")
            } catch (e: Exception) {
                log("خطأ: ${e.message}")
            } finally {
                running.value = false
            }
        }
    }
}
