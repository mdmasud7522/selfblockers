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
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_block_overlay)
        BlockAccessibilityService.overlayShowing = true

        val word = intent?.getStringExtra(EXTRA_SUSPICIOUS_WORD)
        if (!word.isNullOrBlank()) {
            findViewById<TextView>(R.id.blockReasonText)?.text =
                "Suspicious word '$word' blocked by Self Controller."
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
