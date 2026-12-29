package com.s1companion.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val dark = Color.parseColor("#090D14")
    private val cardColor = Color.parseColor("#141B26")
    private val accent = Color.parseColor("#FF9F1C")
    private lateinit var page: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }

        add(label("S1 Companion", 28f, accent))
        add(label("Demo mode: values are entered by you", 14f, Color.LTGRAY))

        valueCard("BATTERY (manual) - tap to edit", "battery", "%", 100, 80)
        valueCard("EST. RANGE (manual) - tap to edit", "range", " km", 200, 90)
        add(card("SCOOTER STATUS", label("Not connected", 24f, Color.WHITE)))

        shortcut("Google Maps", "https://maps.google.com",
            "com.google.android.apps.maps")
        shortcut("YouTube Music", "https://music.youtube.com",
            "com.google.android.apps.youtube.music")
        shortcut("Spotify", "https://open.spotify.com", "com.spotify.music")

        val scroll = ScrollView(this).apply {
            setBackgroundColor(dark)
            fitsSystemWindows = true
            addView(page)
        }
        setContentView(scroll)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun add(view: android.view.View) {
        val params = LinearLayout.LayoutParams(-1, -2)
        params.topMargin = dp(12)
        page.addView(view, params)
    }

    private fun label(value: String, size: Float, tint: Int) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(tint)
        }

    private fun card(title: String, content: TextView) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable().apply {
                setColor(cardColor)
                cornerRadius = dp(16).toFloat()
            }
            addView(label(title, 13f, accent))
            addView(content)
        }

    private fun valueCard(
        title: String, key: String, unit: String, max: Int, start: Int
    ) {
        val prefs = getSharedPreferences("demo", MODE_PRIVATE)
        val value = label("${prefs.getInt(key, start)}$unit", 40f, Color.WHITE)
        val box = card(title, value)

        box.setOnClickListener {
            val input = EditText(this)
            input.inputType = InputType.TYPE_CLASS_NUMBER

            AlertDialog.Builder(this)
                .setTitle("Enter 0 to $max")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val number = input.text.toString().toIntOrNull()
                    if (number != null && number in 0..max) {
                        prefs.edit().putInt(key, number).apply()
                        value.text = "$number$unit"
                    } else {
                        toast("Invalid number")
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        add(box)
    }

    private fun shortcut(name: String, url: String, app: String) {
        val button = Button(this).apply {
            text = name
            setTextColor(dark)
            backgroundTintList = ColorStateList.valueOf(accent)
            setOnClickListener { open(url, app) }
        }
        add(button)
    }

    private fun open(url: String, app: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            startActivity(Intent(intent).setPackage(app))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(intent)
            } catch (e2: ActivityNotFoundException) {
                toast("No app can open this")
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
