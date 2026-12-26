package com.focusmood.app.control

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

/** সব setting এখানে। Token কখনো code-এ hardcode নয় — Joy নিজে Control screen-এ বসাবে। */
object Prefs {
    private const val NAME = "focus_control"
    const val DEFAULT_URL = "https://swapnofilx.duckdns.org/focus-api"
    const val MAX_ALLOWED_APPS = 5

    fun sp(ctx: Context): SharedPreferences = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun serverUrl(ctx: Context): String =
        sp(ctx).getString("server_url", DEFAULT_URL)!!.trimEnd('/')

    fun setServerUrl(ctx: Context, v: String) =
        sp(ctx).edit().putString("server_url", v.trim().trimEnd('/')).apply()

    fun token(ctx: Context): String = sp(ctx).getString("token", "") ?: ""
    fun setToken(ctx: Context, v: String) = sp(ctx).edit().putString("token", v.trim()).apply()

    fun focusActive(ctx: Context): Boolean = sp(ctx).getBoolean("focus_active", false)
    fun focusUntil(ctx: Context): Long = sp(ctx).getLong("focus_until", 0L)

    fun allowedApps(ctx: Context): List<String> {
        val raw = sp(ctx).getString("allowed_apps", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (e: Exception) { JSONArray() }
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotEmpty() }
            .take(MAX_ALLOWED_APPS)
    }

    fun setFocus(ctx: Context, active: Boolean, untilEpochSec: Long, allowed: List<String>) {
        sp(ctx).edit()
            .putBoolean("focus_active", active)
            .putLong("focus_until", untilEpochSec)
            .putString("allowed_apps", JSONArray(allowed.take(MAX_ALLOWED_APPS)).toString())
            .apply()
    }

    fun appBlockOn(ctx: Context) = sp(ctx).getBoolean("app_block", true)
    fun setAppBlock(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("app_block", v).apply()
    fun installBlockOn(ctx: Context) = sp(ctx).getBoolean("install_block", false)
    fun setInstallBlock(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("install_block", v).apply()
}
