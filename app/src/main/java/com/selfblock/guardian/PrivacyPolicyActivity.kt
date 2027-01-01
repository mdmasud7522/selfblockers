package com.selfblock.guardian

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.TextView

class PrivacyPolicyActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_privacy_policy)

        findViewById<TextView>(R.id.policyWarningText).visibility = View.GONE

        findViewById<TextView>(R.id.policyBodyText).text = """
SELF CONTROLLER - PRIVACY POLICY

Last updated: 1 January 2027
Applies to: Self Controller for Android, version 8.0


1. OUR PROMISE IN SHORT

- Self Controller does not request the Android Internet permission.
- We do not collect your personal data.
- We do not receive, sell, rent or share your data with anyone.
- We run no server, and the app has no user account or sign-up.
- The app contains no advertising and no analytics.
- Everything the app checks is processed on your own phone.


2. ABOUT THE APP

Self Controller is a personal self-control tool. It helps you avoid pornographic content, limit time spent on social media, reels and short videos, and keep yourself away from apps you have chosen to block.

To do this, the app needs powerful Android permissions. This policy explains what each one is used for, what is kept on your phone, and what you should understand before turning them on.


3. ACCESSIBILITY SERVICE

The Accessibility Service is the core of the app. When you turn it on, Self Controller can:

- See which app is currently open.
- Read text shown on the screen, including text you type, to detect blocked words and website addresses.
- Take screenshots of the screen to detect explicit images.
- Perform actions such as returning you to the Home screen.
- Show a block screen or a lock screen when needed.

This information is used only to provide the blocking and locking features. It is not used to build a profile of you, and it is not sent to us or to anyone else.

You can turn the service on or off in Android Settings. While protection is armed, the app is designed to make this harder, as described in section 12.


4. SCREEN IMAGES AND ON-DEVICE DETECTION

When image scanning is active, the app takes screenshots and analyses them using detection models that are built into the app and run on your phone.

- Screenshots are processed in temporary memory.
- The app does not save them to your gallery or files.
- They are not uploaded or shown to any person.

Automatic detection is not perfect. It may sometimes block a normal image, or miss an explicit one.


5. TEXT, KEYWORD AND WEBSITE BLOCKING

The app compares on-screen and typed text with a built-in block list and with the words and website addresses you add in Custom Block. The comparison happens on your phone. The app does not keep a record of your messages, browsing history or typing.


6. OTHER PERMISSIONS

Display over other apps
Used to show the block screen or password screen on top of another app.

Device Admin
Used to make the app harder to uninstall on impulse.

View installed apps
Used to list your apps, so you can choose which to block or lock, and to recognise blocked apps. The list is not sent anywhere.

Notifications
Used to tell you about certain blocking actions.

Run at startup
Used so the app knows when your phone has restarted and protection can continue.

Fingerprint (optional)
If you use fingerprint unlock, Android performs the check. Self Controller only learns whether it succeeded. It never sees or stores your fingerprint.


7. BLOCKING AND LOCKING FEATURES

Timed Block
Blocks a chosen app for the hours and minutes you set. It cannot be cancelled early from inside the app.

Permanent Block
Blocks apps by the exact app name you enter, even if the app is not installed yet. There is no option inside the app to remove or edit a permanent block. Check the name carefully before confirming.

App Lock
Requires a separate password, or fingerprint where available, before a chosen app opens.

App Open Lock
Requires a PIN, or fingerprint, to open Self Controller itself.

Custom Block
Lets you add your own words and website addresses to block.

Streak
Keeps a record of your progress on your phone.


8. INFORMATION STORED ON YOUR PHONE

The app stores only what it needs to work:

- Protection and scanning settings.
- Your PINs and App Lock password, as one-way SHA-256 hashes, not as plain text. Use a PIN that is hard to guess.
- Fingerprint on/off preference (not the fingerprint itself).
- Streak history.
- Timed blocks, permanent blocks and App Lock selections.
- Your custom blocked words and websites.

Test (debug) builds also keep a small log of the last 50 image blocks. It contains the date and time, app version, app package name, detection rule, screen region, detection scores and scan duration. It contains no screenshots. It leaves the app only if you copy it from the Help page and share it yourself.


9. BANKING AND FINANCIAL APPS

Certain banking, mobile financial service and crypto apps, such as bKash, Nagad, Binance and MetaMask, are excluded from text and image scanning. The exclusion is based on a built-in list and may not cover every financial app. You can still choose to lock or time-block these apps.


10. DATA SHARING AND LINKS TO OTHER SERVICES

We do not share your data, because we do not receive it.

The Contact Developer page has buttons for WhatsApp, Facebook, Telegram and email. Tapping one opens another app or website, which follows its own privacy policy. We receive only what you choose to send us, and we use it to reply to you and to improve the app.


11. DATA RETENTION AND DELETION

Data stays on your phone while the app needs it. Cloud backup is turned off for this app. Clearing the app's data or uninstalling the app removes the information it stored, including your streak and block lists. There is nothing for us to delete, because we hold no copy.


12. BEFORE YOU TURN PROTECTION ON

Self Controller is intentionally difficult to switch off. After you set a PIN and enable the permissions, turning protection off requires that PIN, and some blocks cannot be undone from inside the app. Only enable these features if this is what you want. No app can guarantee complete protection.


13. CHILDREN

The app does not collect personal information from anyone, including children. If a parent or guardian sets it up on a child's phone, they should explain to the child what the app does.


14. CHANGES TO THIS POLICY

We may update this policy when features change. The latest version will be shown in the app, with a new "Last updated" date.


15. CONTACT US

If you have a question about privacy, use Contact Developer in the app or email:
mdmasudshakh75@gmail.com
""".trim()
    }

    fun goBack(view: android.view.View) { finish() }
}
