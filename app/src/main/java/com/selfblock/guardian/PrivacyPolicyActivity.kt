package com.selfblock.guardian

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class PrivacyPolicyActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_privacy_policy)

        findViewById<TextView>(R.id.policyWarningText).text =
            "Important - read before turning these settings on\n\n" +
            "Turning on this app's settings (Accessibility, Display over other apps, Device Admin) " +
            "lets it read what is shown on your screen in other apps, show a screen on top of other " +
            "apps, and resist being uninstalled in one tap. Once you set a PIN and turn these on, " +
            "turning them back off requires that PIN. That difficulty is this app's entire purpose, " +
            "so only continue if that is what you want."

        findViewById<TextView>(R.id.policyBodyText).text =
            "What this app does\n\n" +
            "Self Controller is a personal self-control tool that runs entirely on your own phone. " +
            "It is meant to help block pornographic content and limit excessive social-media " +
            "scrolling (reels/shorts).\n\n" +

            "Data and privacy\n\n" +
            "This app does not send any data over the internet. Your PIN, streak history, App Lock " +
            "settings, block timers, and custom block list are stored only on your device " +
            "(SharedPreferences). There is no server, no account, and no cloud backup. Text read by " +
            "the Accessibility Service is checked only on the device and is never transmitted " +
            "anywhere.\n\n" +

            "Accessibility Service\n\n" +
            "When enabled, the app reads on-screen text to detect explicit content, enforce App " +
            "Lock, and enforce timed app blocks, then takes action locally on the device.\n\n" +

            "Display over other apps\n\n" +
            "Needed to show the block screen, or the App Lock password screen, on top of whatever " +
            "app triggered it.\n\n" +

            "Device Admin\n\n" +
            "When active, the app cannot be uninstalled in one tap - Device Admin must first be " +
            "turned off from Settings, which this app ties to its PIN flow.\n\n" +

            "Excluded Apps\n\n" +
            "A fixed, built-in list of banking, mobile-financial-service and crypto apps (such as " +
            "bKash, Nagad, Binance, MetaMask) that this app never scans or blocks. This list cannot " +
            "be edited from inside the app.\n\n" +

            "Block Apps\n\n" +
            "Lets you search for any installed app and block it for a chosen number of hours and/or " +
            "minutes. Once set, the app cannot be opened again until the timer ends; there is no way " +
            "to cancel it early.\n\n" +

            "App Lock\n\n" +
            "A separate password (different from the setup PIN) that can be required before chosen " +
            "apps open. The password can be changed, but only by first entering the current one.\n\n" +

            "Custom Block\n\n" +
            "Lets you add your own words or website addresses to be blocked, in addition to the " +
            "app's built-in list. The built-in list itself is never shown anywhere in the app's " +
            "interface.\n\n" +

            "Repeated attempts\n\n" +
            "If a blocked app is attempted 3 times in a row, it is automatically blocked for a " +
            "further 1 hour, regardless of why it was blocked in the first place.\n\n" +

            "Notifications\n\n" +
            "A short notification is shown every time something is blocked, so you know the " +
            "protection is working.\n\n" +

            "Your PIN and App Lock password\n\n" +
            "Both are stored on-device only as a one-way hash (SHA-256), never as plain text, and " +
            "are never sent anywhere.\n\n" +

            "Changes to this policy\n\n" +
            "This policy may be updated over time. For questions, use the Contact Developer option " +
            "on the main screen."
    }

    fun goBack(view: android.view.View) { finish() }
}
