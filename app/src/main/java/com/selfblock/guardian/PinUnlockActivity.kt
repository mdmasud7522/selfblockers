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

        // Change PIN lives inside this 'I know the PIN' flow
        // (5.5, user placement): new-PIN fields and the Change
        // PIN button stay DISABLED until the current PIN above
        // is verified. Wrong/absent current PIN keeps them
        // disabled -- no changing without the old PIN.
        val newPinInput = findViewById<EditText>(R.id.newPinInput)
        val confirmPinInput = findViewById<EditText>(R.id.confirmPinInput)
        val changePinButton = findViewById<Button>(R.id.changePinButton)
        var currentPinVerified = false
        findViewById<Button>(R.id.verifyPinButton).setOnClickListener {
            val stored = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                .getString("pin_hash", null)
            if (stored != null && hash(pinInput.text.toString()) == stored) {
                currentPinVerified = true
                pinInput.isEnabled = false
                for (v in listOf(newPinInput, confirmPinInput, changePinButton)) {
                    v.isEnabled = true; v.alpha = 1f
                }
                error.text = "Current PIN verified. Set the new PIN."
            } else {
                error.text = "Wrong PIN. Change PIN stays disabled."
            }
        }
        changePinButton.setOnClickListener {
            if (!currentPinVerified) return@setOnClickListener
            val n = newPinInput.text.toString()
            when {
                n.length < 4 -> error.text = "Use at least 4 digits."
                n != confirmPinInput.text.toString() ->
                    error.text = "New PIN and confirm do not match."
                else -> {
                    getSharedPreferences("guardian_prefs", MODE_PRIVATE).edit()
                        .putString("pin_hash", hash(n)).apply()
                    android.widget.Toast.makeText(
                        this, "PIN changed.", android.widget.Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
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
