package com.focusmood.app.control

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/**
 * App block + install block (আংশিক)।
 * Focus চালু থাকলে allowed ৫টা app ছাড়া অন্য app খুললেই home-এ ফেরত পাঠায়।
 * Install block: package installer খুললেই home — Device Owner ছাড়া এটা পুরোপুরি
 * আটকানো যায় না, ফাঁক থাকে (সৎ সীমা)।
 * প্রতি ৬০ সেকেন্ডে server থেকে focus state sync করে, যাতে Muse দূর থেকে বদলাতে পারে।
 */
class FocusAccessibilityService : AccessibilityService() {

    @Volatile private var running = false
    private var lastToast = 0L

    private val alwaysAllowed = setOf(
        "com.focusmood.app",
        "com.android.systemui",
        "com.android.settings",          // permission ঠিক করতে লাগে
        "com.google.android.dialer", "com.android.dialer",
        "com.google.android.apps.messaging", "com.android.mms"
    )
    private val installers = setOf(
        "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.android.vending"            // Play Store install screen
    )

    override fun onServiceConnected() {
        running = true
        Thread {
            while (running) {
                try { ApiClient.syncFocus(applicationContext) } catch (e: Exception) { }
                try { Thread.sleep(60_000) } catch (e: InterruptedException) { break }
            }
        }.start()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val ctx = applicationContext

        if (Prefs.installBlockOn(ctx) && pkg in installers) {
            goHome("Install বন্ধ আছে — Focus Mood")
            return
        }
        if (!Prefs.appBlockOn(ctx) || !Prefs.focusActive(ctx)) return
        val until = Prefs.focusUntil(ctx)
        if (until > 0 && System.currentTimeMillis() / 1000 > until) return
        if (pkg in alwaysAllowed || pkg in Prefs.allowedApps(ctx)) return
        // Launcher সবসময় যেতে দাও, নাহলে home-এ ফেরাই আটকে যাবে
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launcher = packageManager.resolveActivity(home, 0)?.activityInfo?.packageName
        if (pkg == launcher) return
        goHome("Focus mode চলছে — এই app এখন বন্ধ")
    }

    private fun goHome(msg: String) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = System.currentTimeMillis()
        if (now - lastToast > 4000) {
            lastToast = now
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onInterrupt() { }
    override fun onDestroy() { running = false; super.onDestroy() }
}
