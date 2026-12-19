package com.selfblock.guardian

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest

class AppOpenLockSetupActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_open_lock_setup)

        val prefs = getSharedPreferences(AppOpenLock.PREFS, MODE_PRIVATE)
        val alreadySet = AppOpenLock.isConfigured(this)

        val infoText = findViewById<TextView>(R.id.openLockInfoText)
        val pinCheckbox = findViewById<CheckBox>(R.id.usePinCheckbox)
        val fingerprintCheckbox = findViewById<CheckBox>(R.id.useFingerprintCheckbox)
        val pinInput = findViewById<EditText>(R.id.openLockPinInput)
        val confirmPinInput = findViewById<EditText>(R.id.openLockConfirmPinInput)
        val saveButton = findViewById<Button>(R.id.saveOpenLockButton)
        val lockedText = findViewById<TextView>(R.id.openLockAlreadySetText)

        if (alreadySet) {
            infoText.visibility = View.GONE
            pinCheckbox.visibility = View.GONE
            fingerprintCheckbox.visibility = View.GONE
            pinInput.visibility = View.GONE
            confirmPinInput.visibility = View.GONE
            saveButton.visibility = View.GONE
            lockedText.visibility = View.VISIBLE
            return
        }

        val canUseBiometric = BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
        if (!canUseBiometric) {
            fingerprintCheckbox.isEnabled = false
            fingerprintCheckbox.text = "Use fingerprint (not available on this device)"
        }

        pinCheckbox.setOnCheckedChangeListener { _, checked ->
            pinInput.visibility = if (checked) View.VISIBLE else View.GONE
            confirmPinInput.visibility = if (checked) View.VISIBLE else View.GONE
        }

        saveButton.setOnClickListener {
            val usePin = pinCheckbox.isChecked
            val useFingerprint = fingerprintCheckbox.isChecked

            if (!usePin) {
                // PIN is required as fallback: fingerprint-only can lock the
                // user out permanently if biometrics stop working.
                Toast.makeText(this, "Set a PIN too — it is the fallback if fingerprint fails.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            var pinHash: String? = null
            if (usePin) {
                val pin = pinInput.text.toString()
                val confirmPin = confirmPinInput.text.toString()
                if (pin.length < 4) {
                    Toast.makeText(this, "PIN must be at least 4 digits.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (pin != confirmPin) {
                    Toast.makeText(this, "PINs don't match.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                pinHash = hash(pin)
            }

            AlertDialog.Builder(this)
                .setTitle("Set App Open Lock?")
                .setMessage("Once set, this cannot be changed or reset from inside the app. Make sure you'll remember it.")
                .setPositiveButton("Set it") { _, _ ->
                    val editor = prefs.edit()
                    if (pinHash != null) editor.putString(AppOpenLock.KEY_PIN_HASH, pinHash)
                    editor.putBoolean(AppOpenLock.KEY_FINGERPRINT_ENABLED, useFingerprint)
                    editor.apply()
                    Toast.makeText(this, "App Open Lock is set.", Toast.LENGTH_LONG).show()
                    finish()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun goBack(view: android.view.View) { finish() }
}
