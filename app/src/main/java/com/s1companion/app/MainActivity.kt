package com.s1companion.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val dark = Color.parseColor("#090D14")
    private val cardColor = Color.parseColor("#141B26")
    private val prefs by lazy { getSharedPreferences("demo", MODE_PRIVATE) }
    private val accent: Int
        get() = Color.parseColor(
            if (prefs.getBoolean("amber", false)) "#FF9F1C" else "#1E90FF")
    private val miles get() = prefs.getBoolean("miles", false)
    private lateinit var page: LinearLayout
    private var onHome = true
    private var speedView: TextView? = null
    private val main = Handler(Looper.getMainLooper())

    private val listener = LocationListener { location ->
        val factor = if (miles) 2.237f else 3.6f
        val speed = if (location.hasSpeed()) (location.speed * factor).toInt() else 0
        speedView?.text = "$speed ${if (miles) "mph" else "km/h"}"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        home()
    }

    override fun onResume() {
        super.onResume()
        startGps()
    }

    override fun onPause() {
        super.onPause()
        getSystemService(LocationManager::class.java).removeUpdates(listener)
    }

    override fun onRequestPermissionsResult(
        code: Int, permissions: Array<out String>, results: IntArray
    ) {
        startGps()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (onHome) finish() else home()
    }

    private fun hasGps() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    private fun startGps() {
        if (!hasGps()) return
        val manager = getSystemService(LocationManager::class.java)
        if (LocationManager.GPS_PROVIDER in manager.allProviders) {
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        }
    }

    private fun home() {
        screen(null)
        add(text("S1 Companion", 30f, accent))
        add(text("Your Ola Scooter Companion", 15f, Color.LTGRAY))
        add(ScooterView(this), dp(180))
        speedView = text(if (hasGps()) "-- km/h" else "Tap for GPS speed", 34f, Color.WHITE)
        speedView?.setOnClickListener {
            requestPermissions(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        }
        add(speedView!!)
        val status = if (ScooterLink.connected) "Connected" else "Not connected"
        val statusColor = if (ScooterLink.connected) Color.parseColor("#4CAF50") else Color.LTGRAY
        add(text("🔋 ${battery()}%     📍 ${distance()}  (demo)", 18f, Color.WHITE))
        add(text(status, 14f, statusColor))
        val mode = prefs.getString("mode", "Eco")
        add(tile("🍃 $mode Mode (label only)") {
            val next = when (mode) { "Eco" -> "Normal"; "Normal" -> "Sport"; else -> "Eco" }
            prefs.edit().putString("mode", next).apply()
            home()
        }, dp(55))
        grid(2, listOf(
            "📍\nNavigate" to { navigation() },
            "🎵\nMusic Player" to { music() },
            "🔳\nAll Apps" to { allApps() },
            "📊\nVehicle Info" to { diagnostics() },
            "🔗\nConnect to Scooter" to { connect() },
            "⚙️\nSettings" to { settings() }
        ))
    }

    private fun connect() {
        screen("Connect to Scooter")
        add(text(
            "1. Turn on your phone's Personal Hotspot.\n" +
            "2. On the scooter screen, go to Settings > Wi-Fi and " +
            "connect it to your hotspot.\n" +
            "3. Keep the scooter screen awake, then tap Auto-Scan below.",
            15f, Color.LTGRAY
        ))

        val own = Scooter.ownAddress()
        add(text(
            if (own != null) "Your hotspot address: $own" else "Turn on your hotspot first",
            13f, if (own != null) Color.parseColor("#4CAF50") else Color.parseColor("#FF5252")
        ))

        val resultText = text("Not scanned yet", 14f, Color.LTGRAY)

        add(tile("🔍 Auto-Scan Network") {
            val base = own?.substringBeforeLast(".")
            if (base == null) {
                toast("Turn on your hotspot first")
                return@tile
            }
            resultText.text = "Scanning... 0 / 254"
            Thread {
                val found = Scooter.scanSubnet(base) { done, total ->
                    main.post { resultText.text = "Scanning... $done / $total" }
                }
                main.post {
                    if (found.isNotEmpty()) {
                        val address = found.first().address
                        ScooterLink.connected = true
                        ScooterLink.address = address
                        prefs.edit().putString("scooter_address", address).apply()
                        resultText.text = "Found: $address" +
                            if (found.size > 1) " (+${found.size - 1} more)" else ""
                        resultText.setTextColor(Color.parseColor("#4CAF50"))
                    } else {
                        ScooterLink.connected = false
                        resultText.text = "Nothing found. Check the scooter is on your " +
                            "hotspot and its screen is awake, then try again."
                        resultText.setTextColor(Color.parseColor("#FF5252"))
                    }
                }
            }.start()
        }, dp(60))
        add(resultText)

        add(text("Or enter the address manually:", 13f, Color.LTGRAY))
        val input = EditText(this)
        input.hint = "Scooter IP or address"
        input.setText(prefs.getString("scooter_address", ""))
        input.setSingleLine()
        add(input)
        add(tile("Test This Address") {
            val address = input.text.toString().trim()
            if (address.isEmpty()) { toast("Type an address first"); return@tile }
            resultText.text = "Testing..."
            Thread {
                val result = Scooter.check(address)
                main.post {
                    ScooterLink.connected = result.reachable
                    if (result.reachable) {
                        ScooterLink.address = address
                        prefs.edit().putString("scooter_address", address).apply()
                        resultText.text = "Connected"
                        resultText.setTextColor(Color.parseColor("#4CAF50"))
                    } else {
                        resultText.text = "Not found at that address"
                        resultText.setTextColor(Color.parseColor("#FF5252"))
                    }
                }
            }.start()
        }, dp(55))

        add(text(
            "Early feature: this only checks whether the scooter's screen " +
            "answers. It does not yet read battery, speed or range from it.",
            12f, Color.GRAY
        ))
    }

    private fun navigation() {
        screen("Navigation")
        val input = EditText(this)
        input.hint = "Search destination..."
        input.setSingleLine()
        add(input)
        add(tile("➤ Start Navigation") {
            val place = input.text.toString().trim()
            if (place.isEmpty()) toast("Type a destination") else navigate(place)
        }, dp(60))
        grid(3, listOf("Home", "Work", "Favorite").map { name ->
            name to {
                val saved = prefs.getString(name, "") ?: ""
                if (saved.isEmpty()) savePlace(name) else navigate(saved)
            }
        })
        add(tile("Edit saved places") {
            val names = arrayOf("Home", "Work", "Favorite")
            AlertDialog.Builder(this)
                .setItems(names) { _, i -> savePlace(names[i]) }
                .show()
        }, dp(55))
    }

    private fun navigate(place: String) =
        open("google.navigation:q=${Uri.encode(place)}&mode=l",
            "com.google.android.apps.maps")

    private fun savePlace(name: String) {
        val input = EditText(this)
        input.setText(prefs.getString(name, ""))
        dialog("$name address", input) {
            prefs.edit().putString(name, input.text.toString().trim()).apply()
        }
    }

    private fun music() {
        screen("Music Player")
        add(text("🎵", 90f, accent))
        add(text("Controls the music already playing", 14f, Color.LTGRAY))
        grid(3, listOf(
            "⏮\nPrevious" to { media(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
            "⏯\nPlay / Pause" to { media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
            "⏭\nNext" to { media(KeyEvent.KEYCODE_MEDIA_NEXT) }
        ))
        grid(2, listOf(
            "🔉\nVolume -" to { volume(AudioManager.ADJUST_LOWER) },
            "🔊\nVolume +" to { volume(AudioManager.ADJUST_RAISE) },
            "YouTube Music" to { open("https://music.youtube.com",
                "com.google.android.apps.youtube.music") },
            "Spotify" to { spotify() }
        ))
    }

    private fun media(key: Int) {
        val audio = getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    private fun volume(direction: Int) {
        getSystemService(AudioManager::class.java).adjustStreamVolume(
            AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun allApps() {
        screen("All Apps")
        grid(3, listOf(
            "🗺️\nMaps" to { open("https://maps.google.com", "com.google.android.apps.maps") },
            "▶️\nYouTube" to { youtube() },
            "🎧\nSpotify" to { spotify() },
            "📞\nPhone" to { start(Intent(Intent.ACTION_DIAL)) },
            "💬\nMessages" to {
                start(Intent.makeMainSelectorActivity(
                    Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING))
            },
            "⚙️\nSettings" to { start(Intent(Settings.ACTION_SETTINGS)) },
            "🔗\nConnect" to { connect() },
            "⛅\nWeather" to { web("https://www.google.com/search?q=weather") },
            "•••\nMore Apps" to { web("https://play.google.com/store") }
        ))
    }

    private fun diagnostics() {
        screen("Diagnostics")
        add(text("${battery()}%  Battery (demo)", 32f, Color.WHITE))
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.progress = battery()
        bar.progressTintList = ColorStateList.valueOf(Color.GREEN)
        add(bar, dp(30))
        grid(2, listOf(
            "${distance()}\nRange (demo)" to { number("range", 200, range()) },
            "${battery()}%\nEdit battery" to { number("battery", 100, battery()) },
            "-- °C\nBattery Temp" to { toast("Needs Connect to Scooter") },
            "-- V\nVoltage" to { toast("Needs Connect to Scooter") },
            "-- A\nCurrent" to { toast("Needs Connect to Scooter") }
        ))
        add(text(
            if (ScooterLink.connected) "Scooter screen reachable" else "Scooter not connected",
            18f, if (ScooterLink.connected) Color.parseColor("#4CAF50") else Color.LTGRAY
        ))
        if (!ScooterLink.connected) {
            add(tile("Connect to Scooter") { connect() }, dp(55))
        }
    }

    private fun settings() {
        screen("Settings")
        val items = listOf(
            "🎨 Appearance: blue / amber" to { flip("amber") },
            "⏱ Units: ${if (miles) "Miles" else "Km"}" to { flip("miles") },
            "🔔 Notifications" to { start(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) },
            "🛵 Scooter Info" to { info("Ola S1 Pro Gen 1 (2023)") },
            "🔗 Connect to Scooter" to { connect() },
            "ℹ️ App Info" to { info("S1 Companion, early version") },
            "↺ Reset demo values" to {
                prefs.edit().remove("battery").remove("range").apply()
                toast("Reset done")
            },
            "⭐ About S1 Companion" to { info("A personal companion app. Not made by Ola.") }
        )
        for ((name, action) in items) add(tile(name, action), dp(65))
    }

    private fun flip(key: String) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply()
        settings()
    }

    private fun battery() = prefs.getInt("battery", 80)
    private fun range() = prefs.getInt("range", 90)
    private fun distance() =
        if (miles) "${(range() * 0.621).toInt()} mi" else "${range()} km"
    private fun youtube() = open("https://www.youtube.com", "com.google.android.youtube")
    private fun spotify() = open("https://open.spotify.com", "com.spotify.music")
    private fun web(url: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun number(key: String, max: Int, current: Int) {
        val input = EditText(this)
        input.setText("$current")
        dialog(if (key == "range") "Range in km, 0 to $max" else "Battery, 0 to $max", input) {
            val n = input.text.toString().toIntOrNull()
            if (n != null && n in 0..max) {
                prefs.edit().putInt(key, n).apply()
                diagnostics()
            } else toast("Invalid number")
        }
    }

    private fun dialog(title: String, input: EditText, save: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Save") { _, _ -> save() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun info(message: String) {
        AlertDialog.Builder(this).setMessage(message).setPositiveButton("OK", null).show()
    }

    private fun screen(title: String?) {
        onHome = title == null
        speedView = null
        page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(16), dp(16), dp(16), dp(16))
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(dark)
        scroll.fitsSystemWindows = true
        scroll.addView(page)
        setContentView(scroll)
        if (title != null) {
            val header = text("‹   $title", 24f, Color.WHITE)
            header.gravity = Gravity.START
            header.setOnClickListener { home() }
            add(header)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun add(view: View, height: Int = -2) {
        val params = LinearLayout.LayoutParams(-1, height)
        params.topMargin = dp(10)
        page.addView(view, params)
    }

    private fun text(value: String, size: Float, tint: Int): TextView {
        val view = TextView(this)
        view.text = value
        view.textSize = size
        view.setTextColor(tint)
        view.gravity = Gravity.CENTER
        return view
    }

    private fun tile(name: String, action: () -> Unit): TextView {
        val view = text(name, 16f, Color.WHITE)
        view.background = GradientDrawable().apply {
            setColor(cardColor)
            cornerRadius = dp(16).toFloat()
        }
        view.setOnClickListener { action() }
        return view
    }

    private fun grid(columns: Int, items: List<Pair<String, () -> Unit>>) {
        for (group in items.chunked(columns)) {
            val row = LinearLayout(this)
            for (i in 0 until columns) {
                val item = group.getOrNull(i)
                val view = if (item != null) tile(item.first, item.second) else View(this)
                val params = LinearLayout.LayoutParams(0, dp(105), 1f)
                params.setMargins(dp(5), 0, dp(5), 0)
                row.addView(view, params)
            }
            add(row)
        }
    }

    private fun open(url: String, app: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            startActivity(Intent(intent).setPackage(app))
        } catch (e: Exception) {
            start(intent)
        }
    }

    private fun start(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            toast("No app can open this")
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private inner class ScooterView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val x = width / 2f
            val u = height / 100f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3 * u
            paint.color = accent
            canvas.drawArc(x - 90 * u, 40 * u, x + 90 * u, 160 * u, 200f, 140f, false, paint)
            paint.strokeWidth = 6 * u
            paint.color = Color.DKGRAY
            canvas.drawLine(x - 70 * u, 25 * u, x + 70 * u, 25 * u, paint)
            paint.style = Paint.Style.FILL
            canvas.drawOval(x - 85 * u, 8 * u, x - 60 * u, 22 * u, paint)
            canvas.drawOval(x + 60 * u, 8 * u, x + 85 * u, 22 * u, paint)
            paint.color = cardColor
            canvas.drawRoundRect(x - 30 * u, 15 * u, x + 30 * u, 100 * u, 20 * u, 20 * u, paint)
            paint.color = Color.WHITE
            canvas.drawRoundRect(x - 20 * u, 28 * u, x + 20 * u, 40 * u, 6 * u, 6 * u, paint)
        }
    }
}

object ScooterLink {
    var connected: Boolean = false
    var address: String = ""
}
