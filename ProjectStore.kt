package com.example.apkhub

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object ProjectStore {

    fun root(ctx: Context): File = File(ctx.filesDir, "projects").apply { mkdirs() }

    fun list(ctx: Context): List<String> =
        root(ctx).listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted() ?: emptyList()

    /** يعيد رسالة خطأ، أو null عند النجاح. */
    fun create(ctx: Context, name: String, pkg: String): String? {
        if (!Regex("[A-Za-z0-9_-]{1,40}").matches(name))
            return "اسم المشروع: حروف إنجليزية وأرقام فقط"
        if (!Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+").matches(pkg))
            return "اسم الحزمة غير صالح (مثال: com.example.myapp)"
        val dir = File(root(ctx), name)
        if (dir.exists()) return "المشروع موجود مسبقًا"
        Template.files(name, pkg).forEach { (path, content) ->
            File(dir, path).apply {
                parentFile?.mkdirs()
                writeText(content)
            }
        }
        return null
    }

    fun delete(ctx: Context, name: String) {
        File(root(ctx), name).deleteRecursively()
    }

    fun files(ctx: Context, project: String): List<String> {
        val dir = File(root(ctx), project)
        return dir.walkTopDown().filter { it.isFile }
            .map { it.relativeTo(dir).path }.sorted().toList()
    }

    private fun safeFile(ctx: Context, project: String, rel: String): File {
        val base = File(root(ctx), project).canonicalFile
        val f = File(base, rel).canonicalFile
        require(f.path.startsWith(base.path + File.separator)) { "مسار غير صالح" }
        return f
    }

    fun read(ctx: Context, project: String, rel: String): String =
        safeFile(ctx, project, rel).readText()

    fun write(ctx: Context, project: String, rel: String, content: String) {
        safeFile(ctx, project, rel).apply {
            parentFile?.mkdirs()
            writeText(content)
        }
    }

    fun readBytes(ctx: Context, project: String, rel: String): ByteArray =
        safeFile(ctx, project, rel).readBytes()

    private val textExt = setOf(
        "kt", "java", "xml", "kts", "gradle", "properties", "yml", "yaml",
        "json", "md", "txt", "pro", "toml", "cfg", "html", "css", "js"
    )

    /** الملفات النصية فقط (للمحرّر). الملفات الثنائية تُرفع مع البناء لكن لا تُعرض. */
    fun textFiles(ctx: Context, project: String): List<String> =
        files(ctx, project).filter {
            it.substringAfterLast('.', "").lowercase() in textExt ||
                it.substringAfterLast('/').startsWith(".")
        }

    fun exportZip(ctx: Context, project: String, uri: Uri) {
        val dir = File(root(ctx), project)
        val out = ctx.contentResolver.openOutputStream(uri) ?: error("تعذّر فتح الملف")
        ZipOutputStream(out).use { zos ->
            files(ctx, project).forEach { rel ->
                zos.putNextEntry(ZipEntry(rel.replace(File.separatorChar, '/')))
                File(dir, rel).inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private val skipDirs = setOf(".git", ".gradle", ".idea")
    private val buildOutputs = Regex("(^|/)build/(outputs|intermediates|generated|tmp|kotlin|reports)(/|$)")

    /** يعيد رسالة خطأ، أو null عند النجاح. */
    fun importZip(ctx: Context, uri: Uri, name: String): String? {
        if (!Regex("[A-Za-z0-9_-]{1,40}").matches(name))
            return "اسم المشروع: حروف إنجليزية وأرقام فقط"
        val dir = File(root(ctx), name)
        if (dir.exists()) return "المشروع موجود مسبقًا"
        dir.mkdirs()
        val base = dir.canonicalFile
        try {
            val input = ctx.contentResolver.openInputStream(uri) ?: error("تعذّر فتح الملف")
            ZipInputStream(input).use { zin ->
                var e = zin.nextEntry
                while (e != null) {
                    val path = e.name.replace('\\', '/')
                    val skip = e.isDirectory ||
                        path.split('/').any { it in skipDirs } ||
                        buildOutputs.containsMatchIn(path)
                    if (!skip) {
                        val target = File(base, path).canonicalFile
                        require(target.path.startsWith(base.path + File.separator)) { "ملف ZIP غير آمن" }
                        target.parentFile?.mkdirs()
                        target.outputStream().use { zin.copyTo(it) }
                    }
                    e = zin.nextEntry
                }
            }
            // إن كان كل شيء داخل مجلد واحد، أخرج المحتوى إلى الجذر
            val children = dir.listFiles().orEmpty()
            if (children.size == 1 && children[0].isDirectory) {
                val tmp = File(dir, ".unwrap_tmp")
                children[0].renameTo(tmp)
                tmp.listFiles().orEmpty().forEach { it.renameTo(File(dir, it.name)) }
                tmp.delete()
            }
            if (files(ctx, name).isEmpty()) {
                dir.deleteRecursively()
                return "الملف فارغ أو ليس مشروعًا"
            }
            return null
        } catch (e: Exception) {
            dir.deleteRecursively()
            return "فشل الاستيراد: ${e.message}"
        }
    }
}
