package com.example.apkhub

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** عميل بسيط لـ GitHub REST API. كل الدوال متزامنة: استدعها من خيط IO. */
class GitHubClient(private val token: String, private val owner: String) {

    private val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
    private val api = "https://api.github.com"
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun builder(url: String) = Request.Builder().url(url)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")

    private fun send(req: Request): Pair<Int, String> =
        http.newCall(req).execute().use { it.code to (it.body?.string() ?: "") }

    private fun get(path: String) = send(builder(api + path).get().build())

    private fun post(path: String, body: JSONObject) =
        send(builder(api + path).post(body.toString().toRequestBody(jsonType)).build())

    private fun put(path: String, body: JSONObject) =
        send(builder(api + path).put(body.toString().toRequestBody(jsonType)).build())

    private fun msg(body: String): String =
        runCatching { JSONObject(body).optString("message") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: body.take(120)

    private fun fail(text: String): Nothing = throw IllegalStateException(text)

    /** ينشئ المستودع (خاص) إن لم يكن موجودًا، ويعيد اسم الفرع الافتراضي. */
    fun ensureRepo(repo: String): String {
        val (code, body) = get("/repos/$owner/$repo")
        if (code == 200) return JSONObject(body).getString("default_branch")
        if (code != 404) fail("GitHub $code: ${msg(body)}")
        val (c2, b2) = post(
            "/user/repos",
            JSONObject().put("name", repo).put("private", true).put("auto_init", true)
        )
        if (c2 != 201) fail("إنشاء المستودع فشل ($c2): ${msg(b2)}")
        return JSONObject(b2).getString("default_branch")
    }

    fun putFile(repo: String, path: String, content: ByteArray, branch: String) {
        val url = "/repos/$owner/$repo/contents/$path"
        val (gc, gb) = get("$url?ref=$branch")
        val body = JSONObject()
            .put("message", "Update $path")
            .put("branch", branch)
            .put("content", Base64.encodeToString(content, Base64.NO_WRAP))
        if (gc == 200) body.put("sha", JSONObject(gb).getString("sha"))
        val (code, resp) = put(url, body)
        if (code !in 200..201) fail("رفع $path فشل ($code): ${msg(resp)}")
    }

    /** يعيد رمز الاستجابة (204 = نجاح). */
    fun dispatch(repo: String, branch: String): Int =
        post(
            "/repos/$owner/$repo/actions/workflows/build.yml/dispatches",
            JSONObject().put("ref", branch)
        ).first

    fun latestRunId(repo: String): Long {
        val (c, b) = get("/repos/$owner/$repo/actions/runs?event=workflow_dispatch&per_page=1")
        if (c != 200) return 0
        val runs = JSONObject(b).getJSONArray("workflow_runs")
        return if (runs.length() > 0) runs.getJSONObject(0).getLong("id") else 0
    }

    fun run(repo: String, runId: Long): JSONObject {
        val (c, b) = get("/repos/$owner/$repo/actions/runs/$runId")
        if (c != 200) fail("قراءة حالة البناء فشلت ($c)")
        return JSONObject(b)
    }

    fun firstArtifactId(repo: String, runId: Long): Long? {
        val (c, b) = get("/repos/$owner/$repo/actions/runs/$runId/artifacts")
        if (c != 200) return null
        val list = JSONObject(b).getJSONArray("artifacts")
        return if (list.length() > 0) list.getJSONObject(0).getLong("id") else null
    }

    fun downloadArtifact(repo: String, artifactId: Long, dest: File) {
        val req = builder("$api/repos/$owner/$repo/actions/artifacts/$artifactId/zip").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) fail("تحميل الملف فشل (${r.code})")
            dest.outputStream().use { out -> r.body!!.byteStream().copyTo(out) }
        }
    }
}
