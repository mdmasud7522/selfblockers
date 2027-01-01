package com.selfblock.guardian

import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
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

    private var alreadySet = false
    private var verifiedForChange = false
    private var biometricInProgress = false
    private var suppressFingerprintListener = false

    private lateinit var verifySection: View
    private lateinit var changeSection: View
    private lateinit var currentPinInput: EditText
    private lateinit var newPinInput: EditText
    private lateinit var fingerprintCheckbox: CheckBox
    private lateinit var errorText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_open_lock_setup)

        val prefs = getSharedPreferences(AppOpenLock.PREFS, MODE_PRIVATE)
        alreadySet = AppOpenLock.isConfigured(this)

        val infoText = findViewById<TextView>(R.id.openLockInfoText)
        val lockedText = findViewById<TextView>(R.id.openLockAlreadySetText)
        verifySection = findViewById(R.id.verifySection)
        changeSection = findViewById(R.id.changeSection)
        val firstSetupSection = findViewById<View>(R.id.firstSetupSection)
        currentPinInput = findViewById(R.id.openLockCurrentPinInput)
        newPinInput = findViewById(R.id.openLockNewPinInput)
        fingerprintCheckbox = findViewById(R.id.useFingerprintCheckbox)
        errorText = findViewById(R.id.openLockErrorText)

        val canUseBiometric = BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

        if (alreadySet) {
            // Change flow (8.7): verify current PIN first (PIN only, no
            // fingerprint in this step); only then do the new PIN field,
            // fingerprint checkbox and CONFIRM appear on the same page.
            infoText.visibility = View.GONE
            firstSetupSection.visibility = View.GONE
            lockedText.visibility = View.VISIBLE
            verifySection.visibility = View.VISIBLE
            changeSection.visibility = View.GONE

            findViewById<Button>(R.id.verifyPinButton).setOnClickListener {
                val currentHash = prefs.getString(AppOpenLock.KEY_PIN_HASH, null)
                val entered = currentPinInput.text.toString()
                if (entered.isEmpty()) {
                    showError("Enter your current PIN.")
                    return@setOnClickListener
                }
                if (currentHash == null || hash(entered) != currentHash) {
                    showError("Current PIN is wrong.")
                    return@setOnClickListener
                }
                hideError()
                verifiedForChange = true
                suppressFingerprintListener = true
                fingerprintCheckbox.isChecked =
                    prefs.getBoolean(AppOpenLock.KEY_FINGERPRINT_ENABLED, false)
                suppressFingerprintListener = false
                newPinInput.text.clear()
                changeSection.visibility = View.VISIBLE
                newPinInput.requestFocus()
                showKeyboard(newPinInput)
            }

            fingerprintCheckbox.setOnCheckedChangeListener { _, checked ->
                if (suppressFingerprintListener || !checked) return@setOnCheckedChangeListener
                // Ticking fingerprint ON verifies it once; cancel/fail
                // unticks. Unticking needs no verification.
                if (!canUseBiometric) {
                    suppressFingerprintListener = true
                    fingerprintCheckbox.isChecked = false
                    suppressFingerprintListener = false
                    Toast.makeText(
                        this,
                        "Fingerprint is not available on this device.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnCheckedChangeListener
                }
                biometricInProgress = true
                verifyFingerprint(
                    onVerified = { biometricInProgress = false },
                    onCancelled = {
                        biometricInProgress = false
                        suppressFingerprintListener = true
                        fingerprintCheckbox.isChecked = false
                        suppressFingerprintListener = false
                        Toast.makeText(
                            this,
                            "Fingerprint not verified — fingerprint stays off.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }

            findViewById<Button>(R.id.confirmChangeButton).setOnClickListener {
                if (!verifiedForChange) {
                    resetToVerifyStep()
                    return@setOnClickListener
                }
                val pin = newPinInput.text.toString()
                if (pin.length < 4) {
                    showError("PIN must be at least 4 digits.")
                    return@setOnClickListener
                }
                prefs.edit()
                    .putString(AppOpenLock.KEY_PIN_HASH, hash(pin))
                    .putBoolean(
                        AppOpenLock.KEY_FINGERPRINT_ENABLED,
                        fingerprintCheckbox.isChecked
                    )
                    .apply()
                AppOpenLock.markVerified()
                Toast.makeText(this, "App Open Lock PIN changed.", Toast.LENGTH_LONG).show()
                resetToVerifyStep()
            }
        } else {
            // First-time setup: same rules as before (PIN + confirm,
            // fingerprint checkbox, one fingerprint verification
            // before saving when available).
            val pinInput = findViewById<EditText>(R.id.openLockPinInput)
            val confirmPinInput = findViewById<EditText>(R.id.openLockConfirmPinInput)
            val fingerprintFirstCheckbox =
                findViewById<CheckBox>(R.id.useFingerprintFirstCheckbox)
            val saveButton = findViewById<Button>(R.id.saveOpenLockButton)

            if (!canUseBiometric) {
                fingerprintFirstCheckbox.isEnabled = false
                fingerprintFirstCheckbox.text =
                    "Use fingerprint (not available on this device)"
            }

            saveButton.setOnClickListener {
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
                val pinHash = hash(pin)
                val useFingerprint = fingerprintFirstCheckbox.isChecked

                fun saveSetup() {
                    prefs.edit()
                        .putString(AppOpenLock.KEY_PIN_HASH, pinHash)
                        .putBoolean(AppOpenLock.KEY_FINGERPRINT_ENABLED, useFingerprint)
                        .apply()
                    AppOpenLock.markVerified()
                    Toast.makeText(this, "App Open Lock is set.", Toast.LENGTH_LONG).show()
                    finish()
                }

                AlertDialog.Builder(this)
                    .setTitle("Set App Open Lock?")
                    .setMessage("This locks Self Controller every time it opens. You can change it later with the current PIN.")
                    .setPositiveButton("Set it") { _, _ ->
                        if (canUseBiometric) {
                            biometricInProgress = true
                            verifyFingerprint(
                                onVerified = {
                                    biometricInProgress = false
                                    saveSetup()
                                },
                                onCancelled = {
                                    biometricInProgress = false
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
    }

    override fun onPause() {
        super.onPause()
        // Leaving the page resets the change flow to the verify step.
        // The fingerprint prompt itself must not trigger that reset.
        if (alreadySet && !biometricInProgress) resetToVerifyStep()
    }

    private fun resetToVerifyStep() {
        verifiedForChange = false
        if (::changeSection.isInitialized) changeSection.visibility = View.GONE
        if (::currentPinInput.isInitialized) currentPinInput.text.clear()
        if (::newPinInput.isInitialized) newPinInput.text.clear()
        hideError()
    }

    private fun showError(message: String) {
        errorText.text = message
        errorText.visibility = View.VISIBLE
    }

    private fun hideError() {
        if (::errorText.isInitialized) errorText.visibility = View.GONE
    }

    private fun showKeyboard(view: View) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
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
