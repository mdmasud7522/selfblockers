package com.selfblock.guardian

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

class HelpActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_help)

        findViewById<TextView>(R.id.helpBodyText).text =
            "Setup (do these in order)\n\n" +
            "1. Save PIN - set a PIN for the setup section, then hand it to someone you trust, " +
            "not yourself. Once set, it stays locked; only \"I know the PIN\" at the bottom of the " +
            "main screen can undo it.\n\n" +
            "2. Enable Accessibility Service - lets the app read on-screen text so it can detect " +
            "and block explicit content, and lets App Lock and Block Apps work.\n\n" +
            "3. Allow \"display over other apps\" - needed to show the block screen on top of " +
            "other apps.\n\n" +
            "4. Activate Device Admin protection - stops the app from being uninstalled in one tap.\n\n" +
            "5. Enable image scanning - optional on-device scan for explicit images (needs a model " +
            "file, see the project README).\n\n" +

            "Iron Will Setting\n\n" +
            "Tracks how many days you have stayed clean, with a live timer, a motivational quote, " +
            "a local rank based on your streak length, and a history of past resets. Everything " +
            "here stays on your device.\n\n" +

            "Excluded Apps\n\n" +
            "A fixed list of banking, mobile-financial and crypto apps that Self Controller never " +
            "scans or blocks, so your money apps are never affected by mistake. This list cannot " +
            "be changed from inside the app.\n\n" +

            "Block Apps\n\n" +
            "Search for any app and tap \"Block for\" to set a block duration in hours and/or " +
            "minutes. Once set, that app cannot be opened again until the timer runs out - there " +
            "is no button anywhere to cancel it early.\n\n" +

            "App Lock\n\n" +
            "Set a password here first - it is separate from the setup PIN. Then switch on the " +
            "apps you want locked. Opening a locked app will ask for this password before it " +
            "opens. You can change the password later, but you must enter the current one first.\n\n" +

            "Custom Block\n\n" +
            "Add any word or website address you personally want blocked. The app's own built-in " +
            "list is never shown anywhere in the app - only the words and sites you add yourself " +
            "appear here, and you can tap one to remove it. Typing something that's already " +
            "blocked (by the built-in list or your own list) shows \"Already blocked\".\n\n" +

            "Blocked 3 times in a row\n\n" +
            "If a blocked app is attempted 3 times in a row, it is automatically hard-blocked for " +
            "1 hour, no matter what triggered the original block (keyword match or an active " +
            "timer).\n\n" +

            "Notifications\n\n" +
            "A short notification appears every time something is blocked, so you always know the " +
            "protection is active.\n\n" +

            "Contact Developer / Privacy Policy\n\n" +
            "Reach the developer, or read the full privacy policy, from the buttons on the main " +
            "screen."

        // 7.9 scan log (debug builds): copy the last 50 image
        // block decisions so a false block can be diagnosed.
        val copyScanLog = findViewById<Button>(R.id.copyScanLogButton)
        if (!BuildConfig.DEBUG) {
            copyScanLog.visibility = View.GONE
        } else {
            copyScanLog.setOnClickListener {
                val entries = getSharedPreferences("scan_log_prefs", MODE_PRIVATE)
                    .getString("entries", "") ?: ""
                val count = if (entries.isEmpty()) 0
                    else entries.split("\n").size
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE)
                    as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText(
                    "scan log",
                    if (entries.isEmpty()) "(no scan log entries)" else entries))
                Toast.makeText(this,
                    "Scan log copied ($count entries)",
                    Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun goBack(view: android.view.View) { finish() }
}
