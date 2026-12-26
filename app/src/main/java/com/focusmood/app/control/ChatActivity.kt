package com.focusmood.app.control

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/**
 * Muse-এর সাথে সরাসরি Chat screen — home-এর নিচের Chat tab থেকে খোলে।
 * Message VPS backend-এ যায়; Muse MCP দিয়ে পড়ে উত্তর পাঠায়
 * (live instant নয়, Refresh চাপলে নতুন উত্তর দেখা যাবে)।
 */
class ChatActivity : Activity() {

    private lateinit var chatBox: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 36)
            setBackgroundColor(Color.parseColor("#0b1712"))
        }
        root.addView(TextView(this).apply {
            text = "💬 Muse-এর সাথে Chat"
            textSize = 20f; setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 8)
        })
        status = TextView(this).apply {
            text = "Message পাঠাও — Muse দেখে উত্তর দেবে, Refresh চাপলে আসবে।"
            textSize = 13f; setTextColor(Color.parseColor("#9db8a8"))
            setPadding(0, 0, 0, 16)
        }
        root.addView(status)

        scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        chatBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(chatBox)
        root.addView(scroll)

        val field = EditText(this).apply {
            hint = "Message লেখো"
            setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
        }
        root.addView(field)
        root.addView(Button(this).apply {
            text = "পাঠাও"
            setOnClickListener {
                val t = field.text.toString().trim()
                if (t.isEmpty()) return@setOnClickListener
                field.setText("")
                addLine("তুমি", t)
                thread {
                    try {
                        ApiClient.sendChat(this@ChatActivity, t)
                        runOnUiThread { status.text = "পাঠানো হয়েছে ✅ উত্তরের জন্য পরে Refresh চাপো।" }
                    } catch (e: Exception) {
                        runOnUiThread {
                            status.text = "পাঠানো হয়নি ❌ আগে Muse tab থেকে connect করো।"
                            Toast.makeText(this@ChatActivity,
                                "Connect করা নেই — Muse tab থেকে pairing code দাও",
                                Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        })
        root.addView(Button(this).apply {
            text = "Refresh — নতুন উত্তর দেখো"
            setOnClickListener { loadChat() }
        })
        setContentView(root)
        loadChat()
    }

    private fun addLine(who: String, text: String) {
        val mine = who == "তুমি"
        chatBox.addView(TextView(this).apply {
            this.text = "$who: $text"
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(20, 12, 20, 12)
            setBackgroundColor(Color.parseColor(if (mine) "#1d4a32" else "#22302a"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = if (mine) Gravity.END else Gravity.START
                setMargins(0, 6, 0, 6)
            }
        })
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun loadChat() {
        thread {
            try {
                val arr = ApiClient.chat(this)
                runOnUiThread {
                    chatBox.removeAllViews()
                    if (arr.length() == 0) {
                        status.text = "এখনো কোনো message নেই — নিচে লিখে পাঠাও।"
                    }
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val who = if (o.optString("sender") == "muse") "Muse" else "তুমি"
                        addLine(who, o.optString("text"))
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Chat আনা যায়নি ❌ আগে Muse tab থেকে connect করো।"
                }
            }
        }
    }
}
