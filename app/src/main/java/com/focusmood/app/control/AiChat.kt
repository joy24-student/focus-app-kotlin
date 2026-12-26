package com.focusmood.app.control

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gemini + OpenRouter chat।
 * Key কখনো code-এ hardcode নয় — Joy নিজে Control screen-এ বসাবে, phone-এর
 * private SharedPreferences-এ থাকে। Model-ও বদলানো যায়।
 * Error পরিষ্কার বাংলায় ফেরত দেয় (key ভুল / quota / network আলাদা করে বলে)।
 */
object AiChat {

    data class Msg(val role: String, val text: String) // role: user | model

    /** provider: "gemini" অথবা "openrouter"। ইতিহাসসহ পাঠায়, উত্তর text ফেরত। */
    fun send(ctx: Context, history: List<Msg>): String {
        val provider = Prefs.aiProvider(ctx)
        return if (provider == "openrouter") sendOpenRouter(ctx, history)
        else sendGemini(ctx, history)
    }

    private fun sendGemini(ctx: Context, history: List<Msg>): String {
        val key = Prefs.geminiKey(ctx)
        if (key.isBlank()) throw Exception("Gemini key বসানো নেই — Control screen-এ নিজের key বসাও")
        val model = Prefs.geminiModel(ctx)
        val contents = JSONArray()
        for (m in history) {
            contents.put(JSONObject()
                .put("role", if (m.role == "user") "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", m.text))))
        }
        val body = JSONObject().put("contents", contents).toString()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
            "$model:generateContent"
        val resp = post(url, body, mapOf("x-goog-api-key" to key))
        val candidates = resp.optJSONArray("candidates")
        val text = candidates?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
            ?.optJSONObject(0)?.optString("text") ?: ""
        if (text.isBlank()) throw Exception("Gemini উত্তর দিল না (model নাম ঠিক আছে কিনা দেখো: $model)")
        return text
    }

    private fun sendOpenRouter(ctx: Context, history: List<Msg>): String {
        val key = Prefs.openRouterKey(ctx)
        if (key.isBlank()) throw Exception("OpenRouter key বসানো নেই — Control screen-এ নিজের key বসাও")
        val model = Prefs.openRouterModel(ctx)
        val messages = JSONArray()
        for (m in history) {
            messages.put(JSONObject()
                .put("role", if (m.role == "user") "user" else "assistant")
                .put("content", m.text))
        }
        val body = JSONObject().put("model", model).put("messages", messages).toString()
        val resp = post(
            "https://openrouter.ai/api/v1/chat/completions", body,
            mapOf("Authorization" to "Bearer $key",
                "HTTP-Referer" to "https://swapnofilx.duckdns.org",
                "X-Title" to "Focus Mood")
        )
        val text = resp.optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.optString("content") ?: ""
        if (text.isBlank()) throw Exception("OpenRouter উত্তর দিল না (model নাম ঠিক আছে কিনা দেখো: $model)")
        return text
    }

    private fun post(url: String, body: String, headers: Map<String, String>): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        for ((k, v) in headers) conn.setRequestProperty(k, v)
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val raw = stream?.bufferedReader()?.readText() ?: ""
        if (code !in 200..299) {
            val detail = try {
                val o = JSONObject(raw)
                o.optJSONObject("error")?.optString("message")
                    ?: o.optString("message", raw.take(200))
            } catch (e: Exception) { raw.take(200) }
            val hint = when (code) {
                400 -> "request/model নাম ভুল হতে পারে"
                401, 403 -> "key ভুল বা মেয়াদ শেষ"
                404 -> "model পাওয়া যায়নি — model নাম বদলাও"
                429 -> "quota/rate limit শেষ — পরে চেষ্টা করো"
                else -> "server error"
            }
            throw Exception("HTTP $code — $hint। $detail")
        }
        return JSONObject(raw)
    }
}
