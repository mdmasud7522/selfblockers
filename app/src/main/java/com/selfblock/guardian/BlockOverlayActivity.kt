package com.selfblock.guardian

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView

class BlockOverlayActivity : Activity() {

    companion object {
        const val EXTRA_SUSPICIOUS_WORD = "suspicious_word"
        const val EXTRA_MATCHED_SNIPPET = "matched_snippet"
        const val EXTRA_BLOCK_REASON = "block_reason"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_block_overlay)
        BlockAccessibilityService.overlayShowing = true

        val reason = intent?.getStringExtra(EXTRA_BLOCK_REASON)
        if (!reason.isNullOrBlank()) {
            findViewById<TextView>(R.id.blockReasonText)?.text = reason
        }
        val word = intent?.getStringExtra(EXTRA_SUSPICIOUS_WORD)
        if (!word.isNullOrBlank()) {
            val snippet = intent?.getStringExtra(EXTRA_MATCHED_SNIPPET)
            findViewById<TextView>(R.id.blockReasonText)?.text =
                "Suspicious word '$word' blocked by Self Controller." +
                    (if (snippet.isNullOrBlank()) ""
                    else "\nMatched in: \"$snippet\"") 
        }

        val home = Intent(Intent.ACTION_MAIN)
        home.addCategory(Intent.CATEGORY_HOME)
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(home)

        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 1200)
    }

    override fun onDestroy() {
        BlockAccessibilityService.overlayShowing = false
        super.onDestroy()
    }

    override fun onBackPressed() {
    }
}
