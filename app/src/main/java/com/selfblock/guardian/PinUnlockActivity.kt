package com.selfblock.guardian

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest

class PinUnlockActivity : FragmentActivity() {

    private var biometricPrompt: BiometricPrompt? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pin_unlock)

        val pinInput = findViewById<EditText>(R.id.pinInput)
        val error = findViewById<TextView>(R.id.pinError)

        // 6.0 verify gate (user): tapping Change PIN must FIRST
        // verify -- fingerprint once if available, otherwise the
        // current PIN typed in the field above. Only a successful
        // verify opens the Change PIN page; wrong PIN / cancel
        // opens nothing. The one-time flag is consumed by
        // ChangePinActivity, so direct entry is impossible.
        findViewById<Button>(R.id.changePinButton).setOnClickListener {
            val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            val stored = prefs.getString("pin_hash", null)
            if (stored == null) {
                error.text = "No PIN has been set up yet."
                return@setOnClickListener
            }
            val entered = pinInput.text.toString()
            when {
                entered.isNotEmpty() && hash(entered) == stored ->
                    openChangePin()
                entered.isNotEmpty() -> {
                    error.text = "Wrong PIN. Change PIN not opened."
                    pinInput.text.clear()
                }
                canUseBiometric() -> showBiometricVerify(pinInput, error)
                else -> {
                    error.text =
                        "Enter your current PIN above, then tap Change PIN."
                    pinInput.requestFocus()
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

    private fun canUseBiometric(): Boolean =
        BiometricManager.from(this).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS

    private fun showBiometricVerify(pinInput: EditText, error: TextView) {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    openChangePin()
                }

                override fun onAuthenticationError(
                    errorCode: Int, errString: CharSequence
                ) {
                    // Cancel / failure: page stays closed, PIN
                    // route remains in the field above.
                    if (!isFinishing) {
                        error.text =
                            "Verify with fingerprint, or enter current PIN " +
                                "above and tap Change PIN."
                        pinInput.requestFocus()
                    }
                }
            }
        )
        biometricPrompt = prompt
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Verify to change PIN")
                .setSubtitle("Use your fingerprint")
                .setNegativeButtonText("Use PIN")
                .build()
        )
    }

    private fun openChangePin() {
        Protection.changePinVerifiedOnce = true
        startActivity(Intent(this, ChangePinActivity::class.java))
    }

    override fun onDestroy() {
        biometricPrompt?.cancelAuthentication()
        super.onDestroy()
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
