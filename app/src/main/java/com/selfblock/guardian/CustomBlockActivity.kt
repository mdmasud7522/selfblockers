package com.selfblock.guardian

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class CustomBlockActivity : Activity() {

    companion object {
        private const val REQ_LOCK = 7001
    }

    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var listView: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 6.0: Custom Block ALWAYS asks the App Open Lock on
        // entry (user video: after 5.9 the lock here was gone --
        // the verified-session shortcut let anyone already inside
        // the app open/remove custom entries with no prompt).
        // Content is never set before the prompt succeeds; Back /
        // cancel finishes without revealing the list. Returning
        // from Custom Block does not clear the app session.
        if (AppOpenLock.isConfigured(this) &&
            !(savedInstanceState != null && AppOpenLock.isVerifiedNow())) {
            AppOpenLock.promptShowing = true
            startActivityForResult(Intent(this, AppOpenLockPromptActivity::class.java), REQ_LOCK)
        } else {
            setupContent()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_LOCK) {
            if (resultCode == Activity.RESULT_OK) {
                setupContent()
            } else {
                finish()
            }
        }
    }

    private fun setupContent() {
        setContentView(R.layout.activity_custom_block)

        prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val input = findViewById<EditText>(R.id.customEntryInput)
        val addButton = findViewById<Button>(R.id.addEntryButton)
        listView = findViewById(R.id.customEntryList)

        addButton.setOnClickListener {
            val entry = input.text.toString().trim()
            if (entry.isEmpty()) return@setOnClickListener
            if (CustomBlocklist.isAlreadyBlocked(prefs, entry)) {
                Toast.makeText(this, "Already blocked", Toast.LENGTH_SHORT).show()
            } else {
                CustomBlocklist.addEntry(prefs, entry)
                input.text.clear()
                Toast.makeText(this, "Added", Toast.LENGTH_SHORT).show()
                refreshList()
            }
        }

        refreshList()
    }

    private fun refreshList() {
        val entries = CustomBlocklist.allEntries(prefs)
        listView.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, entries) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent) as TextView
                view.setTextColor(resources.getColor(R.color.premium_text, theme))
                view.setBackgroundResource(R.drawable.row_card)
                val pad = (12 * resources.displayMetrics.density).toInt()
                view.setPadding(pad, pad, pad, pad)
                return view
            }
        }
        listView.setOnItemClickListener { _, _, position, _ ->
            val entry = entries[position]
            AlertDialog.Builder(this)
                .setTitle("Remove \"$entry\"?")
                .setPositiveButton("Remove") { _, _ ->
                    CustomBlocklist.removeEntry(prefs, entry)
                    refreshList()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    fun goBack(view: android.view.View) { finish() }
}
