package com.selfblock.guardian

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button

class ContactDeveloperActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contact_developer)

        findViewById<Button>(R.id.whatsappButton).setOnClickListener {
            openUrl("https://wa.me/8801788378552")
        }
        findViewById<Button>(R.id.facebookButton).setOnClickListener {
            openUrl("https://www.facebook.com/share/1CXVRDSuLd/")
        }
        findViewById<Button>(R.id.telegramButton).setOnClickListener {
            openUrl("https://t.me/xyz_j")
        }
        findViewById<Button>(R.id.emailButton).setOnClickListener {
            try {
                val intent = Intent(Intent.ACTION_SENDTO)
                intent.data = Uri.parse("mailto:mdmasudshakh75@gmail.com")
                startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    fun goBack(view: android.view.View) { finish() }
}
