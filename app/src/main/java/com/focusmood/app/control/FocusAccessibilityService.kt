package com.focusmood.app.control

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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
    private var lastReelsScan = 0L
    private var lastReelsBlock = 0L

    // Reels/Shorts screen যে app-গুলোতে আটকানো হবে
    private val reelsApps = setOf(
        "com.instagram.android",
        "com.facebook.katana", "com.facebook.lite",
        "com.google.android.youtube"
    )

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
        val pkg = event?.packageName?.toString() ?: return
        val ctx = applicationContext

        // Reels blocker: Instagram/Facebook Reels, YouTube Shorts screen খুললেই Back
        if (Prefs.reelsBlockOn(ctx) && pkg in reelsApps) {
            val now = System.currentTimeMillis()
            if (now - lastReelsScan > 700 && now - lastReelsBlock > 2500) {
                lastReelsScan = now
                if (isReelsScreen(rootInActiveWindow)) {
                    lastReelsBlock = now
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    if (now - lastToast > 4000) {
                        lastToast = now
                        Toast.makeText(ctx, "Reels/Shorts বন্ধ আছে — Focus Mood",
                            Toast.LENGTH_SHORT).show()
                    }
                    return
                }
            }
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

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

    /**
     * Reels/Shorts screen চেনা: selected tab-এর নাম Reels/Shorts, অথবা
     * view id / class নামে reel/shorts player-এর চিহ্ন।
     * সৎ সীমা: app update-এ ভেতরের নাম বদলালে চেনা মিস হতে পারে,
     * মাঝে মাঝে ভুল করে Back-ও যেতে পারে — switch বন্ধ করে দেওয়া যায়।
     */
    private fun isReelsScreen(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var seen = 0
        while (stack.isNotEmpty() && seen < 400) {
            val n = stack.removeLast(); seen++
            val label = ((n.text?.toString() ?: "") + " " +
                (n.contentDescription?.toString() ?: "")).trim().lowercase()
            val id = (n.viewIdResourceName ?: "").lowercase()
            val cls = (n.className?.toString() ?: "").lowercase()
            val tabSelected = n.isSelected &&
                (label == "reels" || label == "shorts" ||
                    label.startsWith("reels ") || label.startsWith("shorts "))
            val playerMark = ("reel" in id || "shorts" in id) &&
                ("player" in id || "viewer" in id || "pager" in id ||
                    "reel" in cls || "shorts" in cls)
            if (tabSelected || playerMark) return true
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
        }
        return false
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
