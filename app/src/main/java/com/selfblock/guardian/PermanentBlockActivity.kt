package com.selfblock.guardian

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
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

/**
 * Permanent Block setup: add app names that stay blocked
 * forever. No remove, edit or undo anywhere, by design.
 */
class PermanentBlockActivity : Activity() {

    private lateinit var nameInput: EditText
    private lateinit var listView: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_permanent_block)

        nameInput = findViewById(R.id.permanentNameInput)
        listView = findViewById(R.id.permanentNameList)

        findViewById<Button>(R.id.addPermanentButton).setOnClickListener {
            confirmAdd()
        }
        refreshList()
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun confirmAdd() {
        val name = nameInput.text.toString().trim()
            .replace(Regex("\\s+"), " ")
        if (name.isEmpty()) {
            Toast.makeText(this, "Type an app name first.", Toast.LENGTH_SHORT).show()
            return
        }
        if (PermanentBlockStore.names(this).any {
                PermanentBlockStore.normalize(it) ==
                    PermanentBlockStore.normalize(name)
            }) {
            Toast.makeText(this, "Already blocked permanently.", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setMessage("This cannot be removed. Block?")
            .setPositiveButton("Block") { _, _ ->
                if (PermanentBlockStore.addName(this, name)) {
                    nameInput.setText("")
                    Toast.makeText(
                        this, "\"$name\" blocked permanently.", Toast.LENGTH_LONG
                    ).show()
                    refreshList()
                } else {
                    Toast.makeText(
                        this, "Already blocked permanently.", Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun refreshList() {
        val names = PermanentBlockStore.names(this)
        listView.adapter = object :
            ArrayAdapter<String>(this, 0, names) {
            override fun getView(
                position: Int, convertView: View?, parent: ViewGroup
            ): View {
                val row = LinearLayout(context)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                val pad = (14 * resources.displayMetrics.density).toInt()
                row.setPadding(pad, pad, pad, pad)
                row.setBackgroundResource(R.drawable.row_card)

                val icon = ImageView(context)
                val iconSize = (24 * resources.displayMetrics.density).toInt()
                icon.layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
                icon.setImageResource(R.drawable.ic_lock_red)
                row.addView(icon)

                val label = TextView(context)
                val labelParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                labelParams.marginStart = pad
                label.layoutParams = labelParams
                label.text = getItem(position)
                label.textSize = 16f
                label.setTextColor(
                    resources.getColor(R.color.premium_text, theme))
                row.addView(label)

                val status = TextView(context)
                status.text = "Blocked permanently"
                status.textSize = 12f
                status.setTextColor(
                    resources.getColor(R.color.premium_text_muted, theme))
                row.addView(status)

                return row
            }
        }
    }

    fun goBack(view: View) { finish() }
}
