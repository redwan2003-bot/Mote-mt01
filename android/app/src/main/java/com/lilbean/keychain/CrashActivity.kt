package com.lilbean.keychain

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Fallback diagnostic screen shown if an unexpected uncaught exception occurs on startup,
 * so the exact stacktrace is visible and copyable instead of a generic OS crash dialog.
 */
class CrashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val trace = intent.getStringExtra(EXTRA_TRACE) ?: "No stacktrace available."

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 36)
        }

        val title = TextView(this).apply {
            text = "Lil Bean Startup Error"
            textSize = 20f
            setPadding(0, 0, 0, 16)
        }

        val copyBtn = Button(this).apply {
            text = "Copy Error Details"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("LilBeanCrash", trace))
                Toast.makeText(this@CrashActivity, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        }

        val scroll = ScrollView(this).apply {
            val body = TextView(this@CrashActivity).apply {
                text = trace
                textSize = 12f
                setTextIsSelectable(true)
            }
            addView(body)
        }

        root.addView(title)
        root.addView(copyBtn)
        root.addView(scroll)
        setContentView(root)
    }

    companion object {
        const val EXTRA_TRACE = "extra_trace"
    }
}
