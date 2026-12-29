package com.selfblock.guardian

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import java.security.MessageDigest

class MainActivity : Activity() {

    private val notificationPermissionRequestCode = 9002
    private val appOpenLockRequestCode = 9003

    private lateinit var pinInput: EditText
    private lateinit var savePinButton: Button
    private lateinit var pinLockedText: TextView

    private lateinit var accessibilityButton: android.view.View
    private lateinit var overlayButton: android.view.View
    private lateinit var adminButton: android.view.View

    private var lockPromptShowing = false
    // Set when the App Open Lock prompt is cancelled (Back): this activity
    // is finishing to Home and onResume must NOT launch the prompt again.
    // onActivityResult runs before onResume, and finish() there does not
    // stop onResume from running -- that ordering was the Back loop.
    private var exitAfterLockCancel = false

    // Scanning state observer: dot turns green/red the moment the
    // service state actually changes (1.6), not on a guessed delay.
    private val scanStateListener: () -> Unit = {
        runOnUiThread {
            if (!isFinishing) {
                refreshStatusIndicators()
                NotificationHelper.checkPermissionWarnings(this)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        pinInput = findViewById(R.id.pinSetupInput)
        savePinButton = findViewById(R.id.savePinButton)
        pinLockedText = findViewById(R.id.pinLockedText)

        accessibilityButton = findViewById(R.id.accessibilityButton)
        overlayButton = findViewById(R.id.overlayButton)
        adminButton = findViewById(R.id.adminButton)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                notificationPermissionRequestCode
            )
        }

        savePinButton.setOnClickListener {
            val pin = pinInput.text.toString()
            if (pin.length < 4) {
                Toast.makeText(this, "Use at least 4 digits", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            getSharedPreferences("guardian_prefs", MODE_PRIVATE).edit()
                .putString("pin_hash", hash(pin))
                .putBoolean(Protection.KEY_ARMED, true)
                .apply()
            pinInput.text.clear()
            Toast.makeText(this, "PIN saved. Hand it to your accountability partner now.", Toast.LENGTH_LONG).show()
            updatePinLockState()
        }

        accessibilityButton.setOnClickListener {
            if (isLockedDown("accessibility")) {
                Toast.makeText(this, "Already enabled and locked. Use 'I know the PIN' to change it.", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        overlayButton.setOnClickListener {
            if (isLockedDown("overlay")) {
                Toast.makeText(this, "Already enabled and locked. Use 'I know the PIN' to change it.", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        adminButton.setOnClickListener {
            if (isLockedDown("admin")) {
                Toast.makeText(this, "Already enabled and locked. Use 'I know the PIN' to change it.", Toast.LENGTH_SHORT).show()
            } else {
                val admin = ComponentName(this, MyDeviceAdminReceiver::class.java)
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                intent.putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Keeps this blocker from being removed with one tap."
                )
                startActivity(intent)
            }
        }

        findViewById<android.view.View>(R.id.imageScanButton).setOnClickListener {
            val scanPrefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            if (ImageScanning.isRunning) {
                // Once scanning is ON it cannot be turned off from here.
                // The only way to stop it is 'Turn protection off' with
                // the correct PIN (PinUnlockActivity turns it off).
                Toast.makeText(this, "Scanning cannot be turned off. Use 'Turn protection off' with your PIN.", Toast.LENGTH_LONG).show()
                refreshStatusIndicators()
                return@setOnClickListener
            }
            // Starting scanning also re-arms protection (5.4):
            // scanning only runs while armed.
            Protection.setArmed(this, true)
            // Toggle ON (3.5): no screencast consent any more.
            // Scanning runs from the accessibility service via
            // takeScreenshot(); turning it on is instant.
            scanPrefs.edit().putBoolean(ImageScanning.KEY_IMAGE_SCAN_ENABLED, true)
                .remove(ImageScanning.KEY_SCAN_LAST_ERROR)
                .remove(ImageScanning.KEY_SCAN_LAST_ERROR_AT)
                .apply()
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
                Toast.makeText(this, "Image scanning needs Android 11 or newer. Keyword blocking still works.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            // Accessibility first (4.9): scanning runs inside the
            // accessibility service, so without it nothing can start.
            // This check used to sit AFTER the model check, and the
            // model check still named the pre-4.8 asset
            // "nsfw_model.tflite" -- renamed to nsfw5_model.tflite in
            // 4.8 -- so it always failed and tapping Start scanning
            // always said "model is not installed yet", even with
            // Accessibility off. That was the 4.8 scanning failure.
            val service = BlockAccessibilityService.instance
            if (service == null) {
                Toast.makeText(this, "Turn Accessibility on first, then tap Start scanning.", Toast.LENGTH_LONG).show()
                refreshStatusIndicators()
                return@setOnClickListener
            }
            val hasModel = try {
                assets.open("nsfw5_model.tflite").use { it.read() >= 0 }
            } catch (_: Exception) { false }
            if (!hasModel) {
                Toast.makeText(this, "Image scanning model is not installed yet. Keyword blocking still works.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            service.refreshImageScanning()
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
            ) {
                // Scanning still runs; only the status-bar lock
                // icon needs the notification permission.
                requestPermissions(
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    notificationPermissionRequestCode
                )
                Toast.makeText(this, "Image scanning is ON. Allow notifications to see the lock icon in the status bar.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Image scanning is ON.", Toast.LENGTH_SHORT).show()
            }
            refreshStatusIndicators()
            NotificationHelper.checkPermissionWarnings(this)
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            handler.postDelayed({ if (!isFinishing) refreshStatusIndicators() }, 900L)
            handler.postDelayed({ if (!isFinishing) refreshStatusIndicators() }, 2500L)
        }

        findViewById<android.view.View>(R.id.streakButton).setOnClickListener {
            startActivity(Intent(this, StreakActivity::class.java))
        }

        findViewById<android.view.View>(R.id.blockAppsButton).setOnClickListener {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }

        findViewById<android.view.View>(R.id.appLockButton).setOnClickListener {
            startActivity(Intent(this, AppLockActivity::class.java))
        }

        findViewById<android.view.View>(R.id.customBlockButton).setOnClickListener {
            startActivity(Intent(this, CustomBlockActivity::class.java))
        }

        findViewById<android.view.View>(R.id.appOpenLockButton).setOnClickListener {
            startActivity(Intent(this, AppOpenLockSetupActivity::class.java))
        }

        findViewById<android.view.View>(R.id.helpButton).setOnClickListener {
            startActivity(Intent(this, HelpActivity::class.java))
        }

        findViewById<android.view.View>(R.id.contactDeveloperButton).setOnClickListener {
            startActivity(Intent(this, ContactDeveloperActivity::class.java))
        }

        findViewById<android.view.View>(R.id.privacyPolicyButton).setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }

        findViewById<android.view.View>(R.id.unlockScreenButton).setOnClickListener {
            if (Protection.hasPin(this) && !Protection.isArmed(this)) {
                // Resume (5.4): turning protection back ON is one
                // tap, no PIN, no re-setup. PIN/admin/scanning
                // preference were all kept while paused.
                Protection.setArmed(this, true)
                if (DeviceOwnerHelper.isDeviceOwner(this)) {
                    DeviceOwnerHelper.lockDownUninstall(this)
                }
                BlockAccessibilityService.instance?.refreshImageScanning()
                Toast.makeText(this, "Protection is ON.", Toast.LENGTH_SHORT).show()
                updatePinLockState()
                refreshStatusIndicators()
                NotificationHelper.checkPermissionWarnings(this)
            } else {
                startActivity(Intent(this, PinUnlockActivity::class.java))
            }
        }
        findViewById<android.view.View>(R.id.changePinButton).setOnClickListener {
            showChangePinDialog()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == appOpenLockRequestCode) {
            lockPromptShowing = false
            if (resultCode != RESULT_OK) {
                exitAfterLockCancel = true
                finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (exitAfterLockCancel || isFinishing) return

        if (AppOpenLock.isConfigured(this) && !AppOpenLock.isVerifiedNow() && !lockPromptShowing) {
            lockPromptShowing = true
            startActivityForResult(
                Intent(this, AppOpenLockPromptActivity::class.java),
                appOpenLockRequestCode
            )
            return
        }

        LockSessionService.start(this)
        ImageScanning.addStateListener(scanStateListener)
        if (Protection.isArmed(this) && DeviceOwnerHelper.isDeviceOwner(this)) {
            DeviceOwnerHelper.lockDownUninstall(this)
        }
        // Accessibility reconnected / returning from Settings while
        // armed with scanning remembered on: resume by itself.
        if (Protection.isArmed(this)) {
            BlockAccessibilityService.instance?.refreshImageScanning()
        }
        updatePinLockState()
        refreshStatusIndicators()
        NotificationHelper.checkPermissionWarnings(this)
        // Scanning/admin/accessibility state can settle a moment after
        // returning from Settings or starting scanning;
        // refresh again so the tile dot actually turns green.
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        handler.postDelayed({ if (!isFinishing) refreshStatusIndicators() }, 900L)
        handler.postDelayed({ if (!isFinishing) refreshStatusIndicators() }, 2500L)
        // If scanning failed to start, the service recorded why.
        // Show it once here too, in case the service toast was
        // suppressed or the process was killed before it showed.
        handler.postDelayed({
            if (!isFinishing && !ImageScanning.isRunning) {
                val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                val err = prefs.getString(ImageScanning.KEY_SCAN_LAST_ERROR, null)
                val at = prefs.getLong(ImageScanning.KEY_SCAN_LAST_ERROR_AT, 0L)
                if (!err.isNullOrEmpty() &&
                    System.currentTimeMillis() - at in 0..120_000L) {
                    Toast.makeText(
                        this,
                        "Image scanning could not start ($err). Tap Start scanning again.",
                        Toast.LENGTH_LONG
                    ).show()
                    prefs.edit()
                        .remove(ImageScanning.KEY_SCAN_LAST_ERROR)
                        .remove(ImageScanning.KEY_SCAN_LAST_ERROR_AT)
                        .apply()
                }
            }
        }, 3000L)
    }

    override fun onPause() {
        ImageScanning.removeStateListener(scanStateListener)
        super.onPause()
    }

    private fun isLockedDown(which: String): Boolean {
        // Locked only while armed; while paused every tile toggles
        // freely even though the PIN stays set (5.4).
        if (!Protection.isArmed(this)) return false
        return when (which) {
            "accessibility" -> isAccessibilityServiceEnabled()
            "overlay" -> Settings.canDrawOverlays(this)
            "admin" -> {
                val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
                dpm.isAdminActive(ComponentName(this, MyDeviceAdminReceiver::class.java))
            }
            else -> false
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean =
        NotificationHelper.isAccessibilityEnabled(this)

    private fun refreshStatusIndicators() {
        applyStatus(accessibilityButton, R.id.accessibilityToggleDot, isAccessibilityServiceEnabled(), isLockedDown("accessibility"))
        applyStatus(overlayButton, R.id.overlayToggleDot, Settings.canDrawOverlays(this), isLockedDown("overlay"))
        val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminOn = dpm.isAdminActive(ComponentName(this, MyDeviceAdminReceiver::class.java))
        applyStatus(adminButton, R.id.adminToggleDot, adminOn, isLockedDown("admin"))
        val scanEnabled = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            .getBoolean(ImageScanning.KEY_IMAGE_SCAN_ENABLED, true)
        val scanOn = scanEnabled && ImageScanning.isRunning
        val scanTile = findViewById<android.view.View>(R.id.imageScanButton)
        applyStatus(scanTile, R.id.imageScanToggleDot, scanOn, scanOn)
        // Once ON the tile is disabled like the other locked core
        // tiles: it cannot be tapped to stop scanning. Only the
        // PIN 'Turn protection off' flow stops it, which also
        // re-enables this tile. If Accessibility stops,
        // scanOn goes false and the tile is tappable again.
        scanTile.isEnabled = !scanOn
        scanTile.isClickable = !scanOn
        // Tile always reads "Start scanning" (screenshot); it never
        // offers to stop. Green only while the service truly runs, so
        // if the system kills projection the dot goes red and tapping
        // restarts scanning.
        findViewById<TextView>(R.id.imageScanTitle).text = "Start"
        findViewById<TextView>(R.id.imageScanSubtitle).text = when {
            scanOn -> "scanning: on"
            !scanEnabled -> "scanning: off"
            else -> "scanning"
        }
        refreshMoreDots()
    }

    /**
     * Red dot on a More card only while that feature is actually active:
     * Block Apps = a timer is running, App Lock = at least one app is
     * locked, Custom Block = custom entries exist. Otherwise no dot.
     */
    private fun refreshMoreDots() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val timerActive = BlockTimerStore.getAllBlocked(prefs).values
            .any { it == Long.MAX_VALUE || it > now }
        val lockActive =
            (prefs.getStringSet("applock_enabled_packages", emptySet())
                ?: emptySet()).isNotEmpty()
        val customActive = CustomBlocklist.allEntries(prefs).isNotEmpty()
        findViewById<android.view.View>(R.id.blockAppsDot).visibility =
            if (timerActive) android.view.View.VISIBLE else android.view.View.GONE
        findViewById<android.view.View>(R.id.appLockDot).visibility =
            if (lockActive) android.view.View.VISIBLE else android.view.View.GONE
        findViewById<android.view.View>(R.id.customBlockDot).visibility =
            if (customActive) android.view.View.VISIBLE else android.view.View.GONE
    }

    /** Pill toggle: green dot at top = ON, red dot at bottom = OFF (screenshot style). */
    private fun applyStatus(tile: android.view.View, dotId: Int, enabled: Boolean, locked: Boolean) {
        val dot = findViewById<android.view.View>(dotId)
        val lp = dot.layoutParams as android.widget.FrameLayout.LayoutParams
        lp.gravity = (if (enabled) android.view.Gravity.TOP else android.view.Gravity.BOTTOM) or
            android.view.Gravity.CENTER_HORIZONTAL
        val m = (3 * resources.displayMetrics.density).toInt()
        lp.topMargin = if (enabled) m else 0
        lp.bottomMargin = if (enabled) 0 else m
        dot.layoutParams = lp
        dot.setBackgroundResource(if (enabled) R.drawable.dot_green else R.drawable.dot_red)
        tile.alpha = if (locked) 0.55f else 1f
    }

    private fun updatePinLockState() {
        val hasPin = Protection.hasPin(this)
        val armed = Protection.isArmed(this)
        val changePin = findViewById<android.view.View>(R.id.changePinButton)
        if (hasPin) {
            pinInput.visibility = android.view.View.GONE
            savePinButton.visibility = android.view.View.GONE
            pinLockedText.visibility = android.view.View.VISIBLE
            pinLockedText.text = if (armed)
                "\uD83D\uDD12 A PIN is already set and locked."
            else
                "\uD83D\uDD12 PIN is set. Protection is OFF -- tap 'Turn protection on' to resume."
            changePin.visibility = android.view.View.VISIBLE
        } else {
            pinInput.visibility = android.view.View.VISIBLE
            savePinButton.visibility = android.view.View.VISIBLE
            pinLockedText.visibility = android.view.View.GONE
            changePin.visibility = android.view.View.GONE
        }
        findViewById<TextView>(R.id.unlockButtonText).text =
            if (hasPin && !armed) "Turn protection on" else "Turn protection off"
    }

    /**
     * Change PIN (5.4, user rule): the new-PIN fields and the save
     * button stay DISABLED until the current PIN is entered and
     * verified. Wrong or absent current PIN keeps them disabled --
     * there is no way to change the PIN without the old one.
     * Cancel changes nothing.
     */
    private fun showChangePinDialog() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val stored = prefs.getString("pin_hash", null) ?: return
        val pad = (20 * resources.displayMetrics.density).toInt()
        fun pinField(hint: String) = EditText(this).apply {
            this.hint = hint
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setPadding(pad / 2, pad / 2, pad / 2, pad / 2)
        }
        val current = pinField("Current PIN")
        val newPin = pinField("New PIN (at least 4 digits)")
        val confirm = pinField("Confirm new PIN")
        val status = TextView(this).apply {
            text = "Enter your current PIN first."
        }
        val verify = Button(this).apply { text = "Verify current PIN" }
        val save = Button(this).apply { text = "Save new PIN" }
        // Disabled until the current PIN is verified.
        newPin.isEnabled = false; confirm.isEnabled = false; save.isEnabled = false
        newPin.alpha = 0.4f; confirm.alpha = 0.4f; save.alpha = 0.4f
        var verified = false
        verify.setOnClickListener {
            if (hash(current.text.toString()) == stored) {
                verified = true
                current.isEnabled = false; verify.isEnabled = false
                newPin.isEnabled = true; confirm.isEnabled = true; save.isEnabled = true
                newPin.alpha = 1f; confirm.alpha = 1f; save.alpha = 1f
                status.text = "Current PIN verified. Set the new PIN."
            } else {
                status.text = "Wrong current PIN. Change PIN stays disabled."
            }
        }
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(current); addView(verify); addView(status)
            addView(newPin); addView(confirm); addView(save)
        }
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("Change PIN")
            .setView(layout)
            .setNegativeButton("Cancel", null)
            .create()
        save.setOnClickListener {
            if (!verified) return@setOnClickListener
            val n = newPin.text.toString()
            when {
                n.length < 4 -> status.text = "Use at least 4 digits."
                n != confirm.text.toString() ->
                    status.text = "New PIN and confirm do not match."
                else -> {
                    prefs.edit().putString("pin_hash", hash(n)).apply()
                    Toast.makeText(this, "PIN changed.", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}