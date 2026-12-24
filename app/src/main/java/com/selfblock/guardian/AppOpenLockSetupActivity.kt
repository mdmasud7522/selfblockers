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
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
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

            fun saveSetup() {
                val editor = prefs.edit()
                if (pinHash != null) editor.putString(AppOpenLock.KEY_PIN_HASH, pinHash)
                editor.putBoolean(AppOpenLock.KEY_FINGERPRINT_ENABLED, useFingerprint)
                editor.apply()
                AppOpenLock.markVerified()
                Toast.makeText(this, "App Open Lock is set.", Toast.LENGTH_LONG).show()
                finish()
            }

            AlertDialog.Builder(this)
                .setTitle("Set App Open Lock?")
                .setMessage("This locks Self Controller every time it opens. You can change it later with the current PIN.")
                .setPositiveButton("Set it") { _, _ ->
                    // Setup verification (2.3): confirm fingerprint once
                    // before saving, like other lock apps. Cancel means
                    // setup is NOT saved. No fingerprint enrolled means
                    // save with PIN only, with a clear note.
                    if (canUseBiometric) {
                        verifyFingerprint(
                            onVerified = { saveSetup() },
                            onCancelled = {
                                Toast.makeText(
                                    this,
                                    "Fingerprint not verified — App Open Lock was not saved.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                    } else {
                        Toast.makeText(
                            this,
                            "Fingerprint not available — saving with PIN only.",
                            Toast.LENGTH_LONG
                        ).show()
                        saveSetup()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun verifyFingerprint(onVerified: () -> Unit, onCancelled: () -> Unit) {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    onVerified()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onCancelled()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Verify fingerprint")
                .setSubtitle("Confirm your fingerprint to finish setting up App Open Lock")
                .setNegativeButtonText("Cancel")
                .build()
        )
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun goBack(view: android.view.View) { finish() }
}
