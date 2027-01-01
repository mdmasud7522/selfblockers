package com.selfblock.guardian

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
            "scans, so your money apps are never scanned by mistake. They can still be locked or " +
            "blocked if you choose. This list cannot " +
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

            "Notifications\n\n" +
            "A short notification appears every time something is blocked, so you always know the " +
            "protection is active.\n\n" +

            "Help & Support / Privacy Policy\n\n" +
            "Reach the developer using the Support icons below, or read the full privacy policy " +
            "from the Privacy Policy button on the main screen."

        // Support actions.
        findViewById<View>(R.id.whatsappButton).setOnClickListener {
            openUrl("https://wa.me/8801788378552")
        }
        findViewById<View>(R.id.facebookButton).setOnClickListener {
            openUrl("https://www.facebook.com/share/1CXVRDSuLd/")
        }
        findViewById<View>(R.id.telegramButton).setOnClickListener {
            openUrl("https://t.me/xyz_j")
        }
        findViewById<View>(R.id.emailButton).setOnClickListener {
            try {
                val intent = Intent(Intent.ACTION_SENDTO)
                intent.data = Uri.parse("mailto:mdmasudshakh75@gmail.com")
                startActivity(intent)
            } catch (_: Exception) {
            }
        }

        // 7.9 scan log (debug builds): copy the last 50 image
        // block decisions so a false block can be diagnosed.
        val copyScanLog = findViewById<Button>(R.id.copyScanLogButton)
        if (!BuildConfig.DEBUG) {
            copyScanLog.visibility = View.GONE
        } else {
            copyScanLog.setOnClickListener {
                val prefs = getSharedPreferences("scan_log_prefs", MODE_PRIVATE)
                val imageEntries = prefs.getString("entries", "") ?: ""
                val keywordEntries = prefs.getString("keyword_entries", "") ?: ""
                val entries = listOf(
                    if (imageEntries.isEmpty()) "" else
                        "--- image blocks ---\n" + imageEntries,
                    if (keywordEntries.isEmpty()) "" else
                        "--- keyword blocks ---\n" + keywordEntries)
                    .filter { it.isNotEmpty() }.joinToString("\n")
                val count = (if (imageEntries.isEmpty()) 0
                    else imageEntries.split("\n").size) +
                    (if (keywordEntries.isEmpty()) 0
                    else keywordEntries.split("\n").size)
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

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    fun goBack(view: android.view.View) { finish() }
}
