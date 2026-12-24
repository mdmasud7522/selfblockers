package com.selfblock.guardian

import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest

class AppLockActivity : FragmentActivity() {

    private lateinit var prefs: SharedPreferences
    private var allApps: List<ApplicationInfo> = emptyList()
    private lateinit var listView: ListView

    // 0 = normal, 1 = verifying current password, 2 = entering new password
    private var changeStage = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_lock)

        prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)

        val passwordInput = findViewById<EditText>(R.id.lockPasswordInput)
        val setPasswordButton = findViewById<Button>(R.id.setPasswordButton)
        val changePasswordButton = findViewById<Button>(R.id.changePasswordButton)
        val searchInput = findViewById<EditText>(R.id.lockSearchInput)
        listView = findViewById(R.id.lockAppListView)

        cleanExcludedSelections()
        allApps = loadLaunchableApps()
        applyFilter("")

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { applyFilter(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        setPasswordButton.setOnClickListener {
            val entered = passwordInput.text.toString()
            when (changeStage) {
                1 -> {
                    val storedHash = prefs.getString("applock_pin_hash", null)
                    if (storedHash != null && hash(entered) == storedHash) {
                        changeStage = 2
                        passwordInput.text.clear()
                        passwordInput.hint = "Choose a new App Lock password"
                        setPasswordButton.text = "Save new password"
                    } else {
                        Toast.makeText(this, "Wrong current password", Toast.LENGTH_SHORT).show()
                        passwordInput.text.clear()
                    }
                }
                else -> {
                    if (entered.length < 4) {
                        Toast.makeText(this, "Use at least 4 digits", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    // Setup verification (2.3): confirm fingerprint once
                    // before saving the password, like other lock apps.
                    // Cancel means the password is NOT saved. No
                    // fingerprint enrolled means save with password
                    // only, with a clear note.
                    fun savePassword() {
                        prefs.edit().putString("applock_pin_hash", hash(entered)).apply()
                        passwordInput.text.clear()
                        changeStage = 0
                        Toast.makeText(this, "App Lock password saved.", Toast.LENGTH_SHORT).show()
                        updatePasswordState()
                    }
                    val canUseBiometric = BiometricManager.from(this)
                        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                        BiometricManager.BIOMETRIC_SUCCESS
                    if (canUseBiometric) {
                        verifyFingerprint(
                            onVerified = { savePassword() },
                            onCancelled = {
                                Toast.makeText(
                                    this,
                                    "Fingerprint not verified — App Lock password was not saved.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                    } else {
                        Toast.makeText(
                            this,
                            "Fingerprint not available — saving with password only.",
                            Toast.LENGTH_LONG
                        ).show()
                        savePassword()
                    }
                }
            }
        }

        changePasswordButton.setOnClickListener {
            changeStage = 1
            passwordInput.visibility = View.VISIBLE
            passwordInput.hint = "Enter current App Lock password"
            setPasswordButton.visibility = View.VISIBLE
            setPasswordButton.text = "Verify"
            changePasswordButton.visibility = View.GONE
        }

        updatePasswordState()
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
                .setSubtitle("Confirm your fingerprint to finish setting up App Lock")
                .setNegativeButtonText("Cancel")
                .build()
        )
    }

    private fun updatePasswordState() {
        val hasPassword = prefs.getString("applock_pin_hash", null) != null
        val passwordInput = findViewById<EditText>(R.id.lockPasswordInput)
        val setPasswordButton = findViewById<Button>(R.id.setPasswordButton)
        val passwordLockedText = findViewById<TextView>(R.id.passwordLockedText)
        val changePasswordButton = findViewById<Button>(R.id.changePasswordButton)
        val appsSection = findViewById<View>(R.id.appsSection)

        if (hasPassword) {
            passwordInput.visibility = View.GONE
            setPasswordButton.visibility = View.GONE
            passwordLockedText.visibility = View.VISIBLE
            changePasswordButton.visibility = View.VISIBLE
            appsSection.visibility = View.VISIBLE
        } else {
            passwordInput.visibility = View.VISIBLE
            passwordInput.hint = "Choose an App Lock password"
            setPasswordButton.visibility = View.VISIBLE
            setPasswordButton.text = "Set App Lock password"
            passwordLockedText.visibility = View.GONE
            changePasswordButton.visibility = View.GONE
            appsSection.visibility = View.GONE
        }
    }

    private var currentQuery: String = ""

    private fun sortedApps(apps: List<ApplicationInfo>): List<ApplicationInfo> {
        val pm = packageManager
        val locked = lockedPackages()
        return apps.sortedWith(compareBy<ApplicationInfo> { if (locked.contains(it.packageName)) 0 else 1 }
            .thenBy { pm.getApplicationLabel(it).toString().lowercase() })
    }

    private fun applyFilter(query: String) {
        currentQuery = query
        val pm = packageManager
        val filtered = if (query.isBlank()) allApps else allApps.filter {
            pm.getApplicationLabel(it).toString().contains(query, ignoreCase = true)
        }
        listView.adapter = LockAppAdapter(sortedApps(filtered))
    }

    private fun loadLaunchableApps(): List<ApplicationInfo> {
        val pm = packageManager
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
        intent.addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, 0)
        val seen = mutableSetOf<String>()
        val infos = mutableListOf<ApplicationInfo>()
        for (r in resolved) {
            val pkg = r.activityInfo.packageName
            if (pkg == packageName || !seen.add(pkg)) continue
            try {
                infos.add(pm.getApplicationInfo(pkg, 0))
            } catch (_: PackageManager.NameNotFoundException) {
            }
        }
        return infos.sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
    }

    private fun cleanExcludedSelections() {
        val locked = lockedPackages()
        val cleaned = locked.filterNot {
            ExcludedApps.isExcludedFromAppLock(this, it)
        }.toMutableSet()
        if (cleaned.size != locked.size) {
            prefs.edit().putStringSet("applock_enabled_packages", cleaned).apply()
        }
    }

    private fun lockedPackages(): MutableSet<String> {
        return HashSet(prefs.getStringSet("applock_enabled_packages", emptySet()) ?: emptySet())
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private inner class LockAppAdapter(apps: List<ApplicationInfo>) :
        ArrayAdapter<ApplicationInfo>(this@AppLockActivity, 0, apps) {

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val info = getItem(position)!!
            val pm = packageManager
            val label = pm.getApplicationLabel(info).toString()
            val icon: Drawable = try { pm.getApplicationIcon(info) } catch (_: Exception) {
                resources.getDrawable(android.R.drawable.sym_def_app_icon, theme)
            }

            val row = LinearLayout(context)
            row.orientation = LinearLayout.VERTICAL
            val pad = (12 * resources.displayMetrics.density).toInt()
            row.setPadding(pad, pad, pad, pad)
            row.setBackgroundResource(R.drawable.row_card)

            val topRow = LinearLayout(context)
            topRow.orientation = LinearLayout.HORIZONTAL
            topRow.gravity = Gravity.CENTER_VERTICAL

            val iconView = ImageView(context)
            val iconSize = (36 * resources.displayMetrics.density).toInt()
            iconView.layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
            iconView.setImageDrawable(icon)
            topRow.addView(iconView)

            val textCol = LinearLayout(context)
            textCol.orientation = LinearLayout.VERTICAL
            val colParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            colParams.marginStart = pad
            textCol.layoutParams = colParams
            val labelView = TextView(context)
            labelView.text = label
            labelView.textSize = 16f
            labelView.setTextColor(resources.getColor(R.color.premium_text, theme))
            textCol.addView(labelView)
            val statusView = TextView(context)
            statusView.setTextColor(resources.getColor(R.color.accent_amber, theme))
            statusView.textSize = 12f
            textCol.addView(statusView)
            topRow.addView(textCol)

            val toggleButton = Button(context)
            toggleButton.isAllCaps = false
            toggleButton.textSize = 13f
            toggleButton.setTextColor(resources.getColor(R.color.premium_text, theme))
            toggleButton.setBackgroundResource(R.drawable.pill_button)
            toggleButton.compoundDrawablePadding = (6 * resources.displayMetrics.density).toInt()
            val hp = (16 * resources.displayMetrics.density).toInt()
            toggleButton.setPadding(hp, 0, hp, 0)
            topRow.addView(toggleButton)

            row.addView(topRow)

            val lockExcluded = ExcludedApps.isExcludedFromAppLock(
                this@AppLockActivity, info.packageName)
            fun refresh() {
                if (lockExcluded) {
                    toggleButton.text = "Protected"
                    toggleButton.isEnabled = false
                    toggleButton.alpha = 0.45f
                    statusView.text = "Settings / launcher — cannot be locked"
                    statusView.visibility = View.VISIBLE
                    return
                }
                val locked = lockedPackages().contains(info.packageName)
                toggleButton.text = if (locked) "Unlock" else "Lock"
                toggleButton.setCompoundDrawablesWithIntrinsicBounds(
                    if (locked) R.drawable.ic_unlock else R.drawable.ic_lock, 0, 0, 0)
                statusView.text = if (locked) "🔒 Locked" else ""
                statusView.visibility = if (locked) View.VISIBLE else View.GONE
            }
            refresh()

            toggleButton.setOnClickListener {
                if (lockExcluded) return@setOnClickListener
                val locked = lockedPackages()
                if (locked.contains(info.packageName)) {
                    locked.remove(info.packageName)
                } else {
                    locked.add(info.packageName)
                }
                prefs.edit().putStringSet("applock_enabled_packages", locked).apply()
                val nowLocked = locked.contains(info.packageName)
                val pos = listView.firstVisiblePosition
                applyFilter(currentQuery)
                listView.setSelection(if (nowLocked) 0 else pos)
            }

            return row
        }
    }

    fun goBack(view: android.view.View) { finish() }
}
