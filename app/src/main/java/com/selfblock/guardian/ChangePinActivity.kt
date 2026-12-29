package com.selfblock.guardian

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import java.security.MessageDigest

/**
 * Change PIN page (5.6), opened from the 'I know the PIN' flow.
 * The old PIN is a must: nothing changes unless it is correct
 * and the new PIN matches its confirmation. Back cancels.
 */
class ChangePinActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 6.0: reachable only through the verify gate in the
        // 'I know the PIN' flow (current PIN or fingerprint).
        // The one-time flag is consumed here; direct entry or a
        // stale reopen without a fresh verify closes at once.
        if (savedInstanceState == null) {
            if (!Protection.changePinVerifiedOnce) {
                finish()
                return
            }
            Protection.changePinVerifiedOnce = false
        }
        setContentView(R.layout.activity_change_pin)

        val oldInput = findViewById<EditText>(R.id.oldPinInput)
        val newInput = findViewById<EditText>(R.id.newPinInput)
        val confirmInput = findViewById<EditText>(R.id.confirmPinInput)
        val error = findViewById<TextView>(R.id.changePinError)

        findViewById<Button>(R.id.savePinButton).setOnClickListener {
            val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            val stored = prefs.getString("pin_hash", null)
            val n = newInput.text.toString()
            when {
                stored == null ->
                    error.text = "No PIN has been set up yet."
                hash(oldInput.text.toString()) != stored ->
                    error.text = "Old PIN is wrong. PIN not changed."
                n.length < 4 ->
                    error.text = "Use at least 4 digits for the new PIN."
                n != confirmInput.text.toString() ->
                    error.text = "New PIN and confirm do not match."
                else -> {
                    prefs.edit().putString("pin_hash", hash(n)).apply()
                    Toast.makeText(this, "PIN changed.", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
