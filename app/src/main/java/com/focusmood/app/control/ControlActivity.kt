package com.focusmood.app.control

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import kotlin.concurrent.thread

/**
 * Muse control screen: server/token, permission, focus (৫ app), tasklist, chat,
 * habit check-in, screentime পাঠানো, alarm, app/install/porn block।
 * সব permission Joy নিজে phone থেকে দেবে — এই screen থেকে সরাসরি Settings-এ যাওয়া যায়।
 */
class ControlActivity : Activity() {

    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var taskBox: LinearLayout
    private lateinit var chatBox: LinearLayout
    private lateinit var permBox: LinearLayout
    private lateinit var focusLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 60)
            setBackgroundColor(Color.parseColor("#0b1712"))
        }
        scroll.addView(root)
        setContentView(scroll)
        build()
    }

    override fun onResume() { super.onResume(); refreshPerms(); refreshFocusLabel() }

    // ---------- ছোট helper ----------
    private fun title(t: String) = TextView(this).apply {
        text = t; textSize = 19f; setTextColor(Color.WHITE)
        setPadding(0, 36, 0, 10)
    }.also { root.addView(it) }

    private fun note(t: String) = TextView(this).apply {
        text = t; textSize = 13f; setTextColor(Color.parseColor("#9db8a8"))
    }.also { root.addView(it) }

    private fun btn(t: String, parent: ViewGroup = root, onClick: () -> Unit) =
        Button(this).apply { text = t; setOnClickListener { onClick() } }
            .also { parent.addView(it) }

    private fun field(hint: String, value: String, password: Boolean = false) =
        EditText(this).apply {
            this.hint = hint; setText(value); setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            if (password) inputType =
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }.also { root.addView(it) }

    private fun toast(m: String) = runOnUiThread {
        Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
    }

    private fun bg(work: () -> String): Thread = thread {
        val msg = try { work() } catch (e: Exception) { "হয়নি: ${e.message}" }
        toast(msg)
    }

    // ---------- screen ----------
    private fun build() {
        title("Muse Control")
        status = note("")

        title("Server")
        val urlField = field("Server URL", Prefs.serverUrl(this))
        note("Token লাগবে না — browser-এ swapnofilx.duckdns.org/focus-api/pair খোলো " +
            "(Admin login থাকতে হবে), ৬ সংখ্যার code এখানে বসাও।")
        val pairField = field("Pairing code (৬ সংখ্যা)", "")
        btn("Code দিয়ে connect করো") {
            Prefs.setServerUrl(this, urlField.text.toString())
            val code = pairField.text.toString().trim()
            bg {
                if (code.length == 6 && ApiClient.redeemPairing(this, code))
                    "Connect হয়ে গেছে ✅ এখন task/chat sync হবে"
                else "Code হয়নি ❌ নতুন code নিয়ে আবার দাও"
            }
        }
        val tokenField = field("Token (সাধারণত লাগবে না)", Prefs.token(this), password = true)
        btn("Save + Test") {
            Prefs.setServerUrl(this, urlField.text.toString())
            Prefs.setToken(this, tokenField.text.toString())
            bg {
                if (ApiClient.health(this)) "Server ঠিক আছে ✅"
                else "Server পাওয়া যাচ্ছে না ❌ URL/token দেখো"
            }
        }

        title("Permission (তুমি নিজে দেবে)")
        permBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(permBox)

        title("Focus Mode — সর্বোচ্চ ৫টা app")
        focusLabel = note("")
        btn("Allowed app বেছে নাও (৫টা)") { pickApps() }
        btn("Focus চালু করো (২ ঘণ্টা)") {
            val until = System.currentTimeMillis() / 1000 + 2 * 3600
            bg {
                ApiClient.pushFocus(this, true, until, Prefs.allowedApps(this))
                "Focus চালু ✅"
            }
        }
        btn("Focus বন্ধ করো") {
            bg { ApiClient.pushFocus(this, false, 0, Prefs.allowedApps(this)); "Focus বন্ধ" }
        }
        btn("Server থেকে sync") {
            bg { ApiClient.syncFocus(this); runOnUiThread { refreshFocusLabel() }; "Sync হয়ে গেছে" }
        }

        title("Block")
        val appBlock = CheckBox(this).apply {
            text = "App block (focus-এ allowed ছাড়া সব বন্ধ)"
            setTextColor(Color.WHITE); isChecked = Prefs.appBlockOn(this@ControlActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setAppBlock(this@ControlActivity, v) }
        }; root.addView(appBlock)
        val installBlock = CheckBox(this).apply {
            text = "Install block (আংশিক — installer খুললেই home)"
            setTextColor(Color.WHITE); isChecked = Prefs.installBlockOn(this@ControlActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setInstallBlock(this@ControlActivity, v) }
        }; root.addView(installBlock)
        val reelsBlock = CheckBox(this).apply {
            text = "Reels blocker (Instagram/Facebook Reels + YouTube Shorts আটকাবে)"
            setTextColor(Color.WHITE); isChecked = Prefs.reelsBlockOn(this@ControlActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setReelsBlock(this@ControlActivity, v) }
        }; root.addView(reelsBlock)
        note("Reels blocker-এর জন্য Accessibility permission লাগবে। App update-এ মাঝে মাঝে মিস হতে পারে।")
        btn("Porn site block চালু (VPN filter)") {
            val prep = VpnService.prepare(this)
            if (prep != null) startActivityForResult(prep, 2001)
            else startService(Intent(this, DnsVpnService::class.java))
            toast("Porn filter চালু হচ্ছে")
        }
        btn("Porn site block বন্ধ") {
            startService(Intent(this, DnsVpnService::class.java).setAction("STOP"))
        }

        title("Tasklist (Muse বানাতে পারে)")
        taskBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(taskBox)
        val taskField = field("নতুন task", "")
        btn("Task যোগ করো") {
            val t = taskField.text.toString().trim()
            if (t.isNotEmpty()) bg { ApiClient.addTask(this, t); loadTasks(); "যোগ হয়েছে" }
        }
        btn("Task refresh") { loadTasks() }

        title("Muse-এর সাথে Chat")
        chatBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(chatBox)
        val chatField = field("Message লেখো", "")
        btn("পাঠাও") {
            val t = chatField.text.toString().trim()
            if (t.isNotEmpty()) bg { ApiClient.sendChat(this, t); loadChat(); "পাঠানো হয়েছে" }
        }
        btn("Chat refresh") { loadChat() }

        title("AI Chat — Gemini / OpenRouter")
        note("Key তুমি নিজে বসাবে, phone-এই থাকে। কোন provider ব্যবহার হবে বেছে নাও।")
        val providerLabel = note("Provider: ${Prefs.aiProvider(this)}")
        btn("Gemini ব্যবহার করো") {
            Prefs.setAiProvider(this, "gemini"); providerLabel.text = "Provider: gemini"
        }
        btn("OpenRouter ব্যবহার করো") {
            Prefs.setAiProvider(this, "openrouter"); providerLabel.text = "Provider: openrouter"
        }
        val geminiKeyField = field("Gemini API key (নিজের)", Prefs.geminiKey(this), password = true)
        val geminiModelField = field("Gemini model", Prefs.geminiModel(this))
        val orKeyField = field("OpenRouter API key (নিজের)", Prefs.openRouterKey(this), password = true)
        val orModelField = field("OpenRouter model", Prefs.openRouterModel(this))
        btn("AI setting save") {
            Prefs.setGeminiKey(this, geminiKeyField.text.toString())
            Prefs.setGeminiModel(this, geminiModelField.text.toString())
            Prefs.setOpenRouterKey(this, orKeyField.text.toString())
            Prefs.setOpenRouterModel(this, orModelField.text.toString())
            toast("AI setting save হয়েছে")
        }
        val aiBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(aiBox)
        val aiHistory = mutableListOf<AiChat.Msg>()
        fun aiLine(who: String, text: String) {
            aiBox.addView(TextView(this).apply {
                this.text = "$who: $text"; setTextColor(Color.WHITE); textSize = 15f
                setPadding(0, 4, 0, 4)
            })
        }
        val aiField = field("AI-কে message লেখো", "")
        btn("AI-কে পাঠাও") {
            val t = aiField.text.toString().trim()
            if (t.isNotEmpty()) {
                aiField.setText("")
                aiLine("তুমি", t)
                aiHistory.add(AiChat.Msg("user", t))
                thread {
                    try {
                        val reply = AiChat.send(this, aiHistory.toList())
                        aiHistory.add(AiChat.Msg("model", reply))
                        runOnUiThread { aiLine(Prefs.aiProvider(this), reply) }
                    } catch (e: Exception) {
                        runOnUiThread { aiLine("Error", e.message ?: "হয়নি") }
                    }
                }
            }
        }

        title("Habit + Screentime")
        btn("আজকের check-in (পড়াশোনা)") {
            bg { ApiClient.checkin(this, "study", 25); "Check-in হয়ে গেছে ✅" }
        }
        btn("আজকের screentime server-এ পাঠাও") {
            if (!ScreenTime.hasUsageAccess(this)) {
                toast("আগে Usage Access permission দাও")
            } else bg {
                val items = ScreenTime.today(this)
                ApiClient.sendScreentime(this, ScreenTime.todayKey(), items)
                "Screentime পাঠানো হয়েছে (${items.length()} app)"
            }
        }

        title("Alarm")
        btn("Alarm set করো") {
            val cal = Calendar.getInstance()
            TimePickerDialog(this, { _, h, m ->
                val at = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                    set(Calendar.SECOND, 0)
                    if (timeInMillis <= System.currentTimeMillis())
                        add(Calendar.DAY_OF_YEAR, 1)
                }
                if (AlarmHelper.set(this, at.timeInMillis, "Focus alarm"))
                    toast("Alarm set: $h:${"%02d".format(m)}")
                else toast("আগে Exact Alarm permission দাও")
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show()
        }

        loadTasks(); loadChat()
    }

    // ---------- permission ----------
    private fun refreshPerms() {
        if (!::permBox.isInitialized) return
        permBox.removeAllViews()
        fun row(label: String, ok: Boolean, intent: Intent) {
            btn("$label — ${if (ok) "দেওয়া আছে ✅" else "দাও ❌"}", permBox) {
                try { startActivity(intent) } catch (e: Exception) { toast("Settings খুলল না") }
            }
        }
        row("Usage Access (screentime)", ScreenTime.hasUsageAccess(this),
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        row("Accessibility (app/install block)", isAccessibilityOn(),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        row("Exact Alarm", AlarmHelper.canExact(this),
            if (Build.VERSION.SDK_INT >= 31)
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:$packageName"))
            else Intent(Settings.ACTION_SETTINGS))
        note("VPN permission porn block চালুর সময় phone নিজে চাইবে।")
    }

    private fun isAccessibilityOn(): Boolean {
        val expected = ComponentName(this, FocusAccessibilityService::class.java)
            .flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    // ---------- focus ----------
    private fun refreshFocusLabel() {
        if (!::focusLabel.isInitialized) return
        val apps = Prefs.allowedApps(this)
        focusLabel.text = "Focus: ${if (Prefs.focusActive(this)) "চালু" else "বন্ধ"} · " +
            "allowed ${apps.size}/৫: ${apps.joinToString(", ")}"
    }

    private fun pickApps() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }.sortedBy { it.second.lowercase() }
        val names = apps.map { it.second }.toTypedArray()
        val checked = apps.map { it.first in Prefs.allowedApps(this) }.toBooleanArray()
        AlertDialog.Builder(this)
            .setTitle("সর্বোচ্চ ৫টা app")
            .setMultiChoiceItems(names, checked) { _, which, isChecked ->
                checked[which] = isChecked
                if (checked.count { it } > Prefs.MAX_ALLOWED_APPS) {
                    checked[which] = false
                    toast("৫টার বেশি হবে না")
                    // dialog আবার খুলে ঠিক অবস্থা দেখাও
                }
            }
            .setPositiveButton("Save") { _, _ ->
                val chosen = apps.filterIndexed { i, _ -> checked[i] }
                    .map { it.first }.take(Prefs.MAX_ALLOWED_APPS)
                Prefs.setFocus(this, Prefs.focusActive(this), Prefs.focusUntil(this), chosen)
                refreshFocusLabel()
                bg {
                    ApiClient.pushFocus(this, Prefs.focusActive(this),
                        Prefs.focusUntil(this), chosen); "Allowed app save হয়েছে"
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    // ---------- task / chat ----------
    private fun loadTasks(): Thread = thread {
        try {
            val arr = ApiClient.tasks(this)
            runOnUiThread {
                taskBox.removeAllViews()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val done = o.optInt("done") == 1
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    row.addView(TextView(this).apply {
                        text = "${if (done) "✅" else "⬜"} ${o.optString("title")}"
                        setTextColor(Color.WHITE); textSize = 15f
                        layoutParams = LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    if (!done) btn("Done", row) {
                        bg { ApiClient.doneTask(this, o.optInt("id")); loadTasks(); "Done ✅" }
                    }
                    taskBox.addView(row)
                }
                if (arr.length() == 0) taskBox.addView(TextView(this).apply {
                    text = "কোনো task নেই"; setTextColor(Color.GRAY)
                })
            }
        } catch (e: Exception) { toast("Task আনা যায়নি: ${e.message}") }
    }

    private fun loadChat(): Thread = thread {
        try {
            val arr = ApiClient.chat(this)
            runOnUiThread {
                chatBox.removeAllViews()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val who = if (o.optString("sender") == "joy") "তুমি" else "Muse"
                    chatBox.addView(TextView(this).apply {
                        text = "$who: ${o.optString("text")}"
                        setTextColor(Color.WHITE); textSize = 15f
                        setPadding(0, 4, 0, 4)
                    })
                }
                if (arr.length() == 0) chatBox.addView(TextView(this).apply {
                    text = "এখনো message নেই"; setTextColor(Color.GRAY)
                })
            }
        } catch (e: Exception) { toast("Chat আনা যায়নি: ${e.message}") }
    }
}
