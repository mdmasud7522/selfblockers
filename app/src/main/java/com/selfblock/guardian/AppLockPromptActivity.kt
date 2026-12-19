package com.selfblock.guardian

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import java.security.MessageDigest

class AppLockPromptActivity : Activity() {

    companion object {
        const val EXTRA_PACKAGE = "locked_package"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_lock_prompt)

        val targetPackage = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        val pinInput = findViewById<EditText>(R.id.lockPinInput)
        val unlockButton = findViewById<Button>(R.id.unlockButton)

        unlockButton.setOnClickListener {
            val entered = pinInput.text.toString()
            val storedHash = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                .getString("applock_pin_hash", null)
            if (storedHash != null && hash(entered) == storedHash) {
                BlockAccessibilityService.markUnlocked(targetPackage)
                // Bring the unlocked app back to front explicitly so the
                // user lands in it (and the grace session keeps it open).
                try {
                    val launch = packageManager.getLaunchIntentForPackage(targetPackage)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        startActivity(launch)
                    }
                } catch (_: Exception) {}
                finish()
            } else {
                Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show()
                pinInput.text.clear()
            }
        }
    }

    override fun onBackPressed() {
        val homeIntent = Intent(Intent.ACTION_MAIN)
        homeIntent.addCategory(Intent.CATEGORY_HOME)
        homeIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(homeIntent)
        finish()
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}