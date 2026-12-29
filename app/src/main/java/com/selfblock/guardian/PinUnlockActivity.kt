package com.selfblock.guardian

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import java.security.MessageDigest

class PinUnlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pin_unlock)

        val pinInput = findViewById<EditText>(R.id.pinInput)
        val error = findViewById<TextView>(R.id.pinError)

        // 5.6: Change PIN opens its own page (user: the disabled
        // in-page fields looked ugly). Old PIN is still a must,
        // entered on that page.
        findViewById<Button>(R.id.changePinButton).setOnClickListener {
            startActivity(Intent(this, ChangePinActivity::class.java))
        }

        findViewById<Button>(R.id.unlockButton).setOnClickListener {
            val entered = pinInput.text.toString()
            val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            val stored = prefs.getString("pin_hash", null)

            if (stored == null) {
                error.text = "No PIN has been set up yet."
                return@setOnClickListener
            }

            if (hash(entered) == stored) {
                // 5.4 pause, not teardown: PIN stays set, Device
                // Admin stays as it is, scanning preference is
                // remembered. Only the armed flag goes off, so
                // guards/scanning pause and tiles toggle freely;
                // 'Turn protection on' resumes with no new PIN.
                // Before, this deleted the PIN, deactivated admin
                // and cleared scanning, forcing full re-setup.
                DeviceOwnerHelper.unlockUninstall(this)
                Protection.setArmed(this, false)
                BlockAccessibilityService.instance?.refreshImageScanning()
                ImageScanning.setRunning(this, false)
                android.widget.Toast.makeText(this,
                    "Protection is OFF. Your PIN is kept -- tap 'Turn protection on' to resume.",
                    android.widget.Toast.LENGTH_LONG).show()
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            } else {
                error.text = "Wrong PIN."
            }
        }
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
