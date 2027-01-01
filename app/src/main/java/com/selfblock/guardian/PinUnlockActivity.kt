package com.selfblock.guardian

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import java.security.MessageDigest

/**
 * PIN page: unlock / turn off protection, and change the main
 * setup PIN on this same page. Verification here is by PIN
 * ONLY -- no fingerprint anywhere in this flow. The current PIN
 * is mandatory: the new-PIN field only appears after the
 * current PIN typed above verifies, and leaving the page
 * resets back to the start state.
 */
class PinUnlockActivity : Activity() {

    private lateinit var pinInput: EditText
    private lateinit var newPinInput: EditText
    private lateinit var newPinSection: View
    private lateinit var unlockButton: Button
    private lateinit var changePinButton: View
    private lateinit var applyChangeButton: Button
    private lateinit var error: TextView

    // True only between a correct current PIN and the change
    // being saved (or the page being left, which resets it).
    private var currentPinVerified = false
    private var newPinVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pin_unlock)

        pinInput = findViewById(R.id.pinInput)
        newPinInput = findViewById(R.id.newPinInput)
        newPinSection = findViewById(R.id.newPinSection)
        unlockButton = findViewById(R.id.unlockButton)
        changePinButton = findViewById(R.id.changePinButton)
        applyChangeButton = findViewById(R.id.applyChangePinButton)
        error = findViewById(R.id.pinError)

        showStartState()

        findViewById<View>(R.id.backButton).setOnClickListener { finish() }

        changePinButton.setOnClickListener {
            val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            val stored = prefs.getString("pin_hash", null)
            if (stored == null) {
                error.text = "No PIN has been set up yet."
                return@setOnClickListener
            }
            val entered = pinInput.text.toString()
            when {
                entered.isEmpty() -> {
                    currentPinVerified = false
                    newPinSection.visibility = View.GONE
                    error.text =
                        "Enter your current PIN above, then tap Change PIN."
                    focusWithKeyboard(pinInput)
                }
                hash(entered) == stored -> {
                    currentPinVerified = true
                    pinInput.text.clear()
                    error.text = ""
                    showNewPinState()
                }
                else -> {
                    currentPinVerified = false
                    newPinSection.visibility = View.GONE
                    error.text = "Wrong PIN."
                    pinInput.text.clear()
                    focusWithKeyboard(pinInput)
                }
            }
        }

        findViewById<ImageButton>(R.id.newPinEyeButton).setOnClickListener {
            newPinVisible = !newPinVisible
            val selection = newPinInput.selectionEnd
            newPinInput.inputType = if (newPinVisible) {
                InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_VARIATION_NORMAL
            } else {
                InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_VARIATION_PASSWORD
            }
            if (selection >= 0) newPinInput.setSelection(selection)
            focusWithKeyboard(newPinInput)
        }

        applyChangeButton.setOnClickListener {
            // No bypass: without a verified current PIN in this
            // visit, nothing can be saved.
            if (!currentPinVerified) {
                showStartState()
                return@setOnClickListener
            }
            val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            val stored = prefs.getString("pin_hash", null)
            val n = newPinInput.text.toString()
            when {
                stored == null -> {
                    showStartState()
                    error.text = "No PIN has been set up yet."
                }
                n.length < 4 ->
                    error.text = "Use at least 4 digits for the new PIN."
                else -> {
                    prefs.edit().putString("pin_hash", hash(n)).apply()
                    Toast.makeText(this, "PIN changed", Toast.LENGTH_SHORT).show()
                    showStartState()
                }
            }
        }

        unlockButton.setOnClickListener {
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
                DeviceOwnerHelper.unlockUninstall(this)
                Protection.setArmed(this, false)
                BlockAccessibilityService.instance?.refreshImageScanning()
                ImageScanning.setRunning(this, false)
                Toast.makeText(this,
                    "Protection is OFF. Your PIN is kept -- tap 'Turn protection on' to resume.",
                    Toast.LENGTH_LONG).show()
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            } else {
                error.text = "Wrong PIN."
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Leaving the page (Back, Home, screen off, another app)
        // resets to the start state: the verified flag and any
        // typed new PIN never survive leaving.
        if (::pinInput.isInitialized) showStartState()
    }

    private fun showStartState() {
        currentPinVerified = false
        newPinVisible = false
        pinInput.text.clear()
        newPinInput.text.clear()
        error.text = ""
        newPinInput.inputType = InputType.TYPE_CLASS_NUMBER or
            InputType.TYPE_NUMBER_VARIATION_PASSWORD
        pinInput.visibility = View.VISIBLE
        unlockButton.visibility = View.VISIBLE
        changePinButton.visibility = View.VISIBLE
        newPinSection.visibility = View.GONE
    }

    private fun showNewPinState() {
        // One page, like App Open Lock: the start section stays
        // and the new-PIN section appears below it.
        pinInput.visibility = View.VISIBLE
        unlockButton.visibility = View.VISIBLE
        changePinButton.visibility = View.VISIBLE
        newPinSection.visibility = View.VISIBLE
        focusWithKeyboard(newPinInput)
    }

    private fun focusWithKeyboard(field: EditText) {
        field.requestFocus()
        field.post {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
