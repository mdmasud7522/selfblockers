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

        val currentPinInput = findViewById<EditText>(R.id.openLockCurrentPinInput)
        if (alreadySet) {
            // Changeable, but only with the current PIN: show the form
            // pre-filled (PIN + fingerprint on) instead of a dead end.
            infoText.visibility = View.GONE
            lockedText.visibility = View.VISIBLE
            currentPinInput.visibility = View.VISIBLE
            pinCheckbox.isChecked = true
            pinInput.visibility = View.VISIBLE
            pinInput.hint = "New PIN"
            confirmPinInput.visibility = View.VISIBLE
            confirmPinInput.hint = "Confirm new PIN"
            fingerprintCheckbox.isChecked =
                prefs.getBoolean(AppOpenLock.KEY_FINGERPRINT_ENABLED, false)
            saveButton.text = "Change App Open Lock"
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

            if (alreadySet) {
                val currentHash = prefs.getString(AppOpenLock.KEY_PIN_HASH, null)
                if (currentHash == null ||
                    hash(currentPinInput.text.toString()) != currentHash) {
                    Toast.makeText(this, "Current PIN is wrong.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            }

            AlertDialog.Builder(this)
                .setTitle("Set App Open Lock?")
                .setMessage("This locks Self Controller every time it opens. You can change it later with the current PIN.")
                .setPositiveButton("Set it") { _, _ ->
                    val editor = prefs.edit()
                    if (pinHash != null) editor.putString(AppOpenLock.KEY_PIN_HASH, pinHash)
                    editor.putBoolean(AppOpenLock.KEY_FINGERPRINT_ENABLED, useFingerprint)
                    editor.apply()
                    AppOpenLock.markVerified()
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
