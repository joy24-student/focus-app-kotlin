package com.focusmood.app.control

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/** VPS backend-এর সাথে কথা। সব call background thread-এ চালাতে হবে। */
object ApiClient {

    private fun conn(ctx: Context, path: String, method: String): HttpURLConnection {
        val c = URL(Prefs.serverUrl(ctx) + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 10000
        c.readTimeout = 15000
        val t = Prefs.token(ctx)
        if (t.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $t")
        if (method == "POST") c.setRequestProperty("Content-Type", "application/json")
        return c
    }

    private fun read(c: HttpURLConnection): String {
        val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
        val text = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        if (c.responseCode !in 200..299) throw Exception("HTTP ${c.responseCode}: $text")
        return text
    }

    fun get(ctx: Context, path: String): String = read(conn(ctx, path, "GET"))

    fun post(ctx: Context, path: String, body: JSONObject): String {
        val c = conn(ctx, path, "POST")
        c.doOutput = true
        c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        return read(c)
    }

    /** Pairing code দিয়ে token এনে save করে। Code admin page থেকে Joy নিজে দেখবে। */
    fun redeemPairing(ctx: Context, code: String): Boolean {
        val o = JSONObject(post(ctx, "/api/pair/redeem",
            JSONObject().put("code", code.trim())))
        val t = o.optString("token")
        if (t.isEmpty()) return false
        Prefs.setToken(ctx, t)
        return true
    }

    fun health(ctx: Context): Boolean = try {
        JSONObject(get(ctx, "/api/health")).optBoolean("ok")
    } catch (e: Exception) { false }

    fun tasks(ctx: Context): JSONArray = JSONArray(get(ctx, "/api/tasks"))
    fun addTask(ctx: Context, title: String) =
        post(ctx, "/api/tasks", JSONObject().put("title", title))
    fun doneTask(ctx: Context, id: Int) =
        post(ctx, "/api/tasks/$id/done", JSONObject())

    fun chat(ctx: Context): JSONArray = JSONArray(get(ctx, "/api/chat"))
    fun sendChat(ctx: Context, text: String) =
        post(ctx, "/api/chat", JSONObject().put("text", text))

    fun checkin(ctx: Context, note: String, minutes: Int) =
        post(ctx, "/api/checkin", JSONObject().put("note", note).put("minutes", minutes))

    fun sendScreentime(ctx: Context, day: String, items: JSONArray) =
        post(ctx, "/api/screentime", JSONObject().put("day", day).put("items", items))

    /** Server থেকে focus state এনে phone-এ cache করে। */
    fun syncFocus(ctx: Context): JSONObject {
        val o = JSONObject(get(ctx, "/api/focus"))
        val arr = try { JSONArray(o.optString("allowed_apps", "[]")) } catch (e: Exception) { JSONArray() }
        val allowed = (0 until arr.length()).map { arr.optString(it) }
        Prefs.setFocus(ctx, o.optInt("active") == 1, o.optLong("until"), allowed)
        return o
    }

    fun pushFocus(ctx: Context, active: Boolean, untilEpochSec: Long, allowed: List<String>) {
        val body = JSONObject()
            .put("active", active)
            .put("until", untilEpochSec)
            .put("allowed_apps", JSONArray(allowed.take(Prefs.MAX_ALLOWED_APPS)))
        post(ctx, "/api/focus", body)
        Prefs.setFocus(ctx, active, untilEpochSec, allowed)
    }
}
