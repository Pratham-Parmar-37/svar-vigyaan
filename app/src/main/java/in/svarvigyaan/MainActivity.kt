package com.pratham.svarvigyaan

import android.Manifest
import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : Activity() {
    private val requestLocationCode = 401
    private val preferences by lazy { getSharedPreferences("svar_location", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!hasLocationPermission()) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), requestLocationCode)
        } else {
            refreshLocationFromDevice()
        }
        render()
    }

    private fun hasLocationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Suppress("MissingPermission")
    private fun refreshLocationFromDevice() {
        if (!hasLocationPermission()) return
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        val candidates = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { provider -> try { manager.getLastKnownLocation(provider) } catch (_: Exception) { null } }
        val best: Location? = candidates.minByOrNull { it.accuracy }
        if (best != null) {
            preferences.edit()
                .putFloat("latitude", best.latitude.toFloat())
                .putFloat("longitude", best.longitude.toFloat())
                .putString("location_source", "Device location")
                .apply()
        }
    }

    @Deprecated("Deprecated by Android; retained for broad API compatibility.")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == requestLocationCode) {
            if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) refreshLocationFromDevice()
            render()
        }
    }

    private fun render() {
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val latitude = preferences.getFloat("latitude", 19.0760f).toDouble()
        val longitude = preferences.getFloat("longitude", 72.8777f).toDouble()
        val locationSource = preferences.getString("location_source", "Mumbai default · grant location for local sunrise") ?: "Mumbai default"
        val schedule = ScheduleFactory.currentWindow(now, zone, latitude, longitude)
        val state = schedule.stateAt(now)
        val moon = PanchangCalculator.moonPhase(now)
        val currentTithi = PanchangCalculator.tithiAt(now)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(24))
            setBackgroundColor(0xFF101A2B.toInt())
        }

        fun text(value: String, size: Float, color: Int = 0xFFF1EBDD.toInt(), bold: Boolean = false): TextView =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                gravity = Gravity.CENTER
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(3), dp(5), dp(3), dp(5))
            }

        root.addView(text(DateTimeFormatter.ofPattern("EEEE  ·  d MMMM yyyy").withZone(zone).format(now), 13f, 0xFFAFBBD0.toInt()))

        val moonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(12))
        }
        moonRow.addView(MoonGlyphView(this, moon), LinearLayout.LayoutParams(dp(62), dp(62)))
        val moonInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        moonInfo.addView(text(moon.name, 17f, 0xFFE7D7B1.toInt(), true))
        moonInfo.addView(text((moon.illumination * 100).toInt().toString() + "% illuminated · " + (if (moon.waxing) "Waxing" else "Waning"), 12f, 0xFF9EACC0.toInt()))
        moonInfo.addView(text("Current Tithi · " + currentTithi.displayName, 12f, 0xFFE0C997.toInt()))
        moonInfo.addView(text(
            "Tithi group · " + currentTithi.groupLabel +
                " · Day " + currentTithi.number +
                " · " + PanchangCalculator.firstSwara(currentTithi).name,
            12f, 0xFFE0C997.toInt()
        ))
        moonRow.addView(moonInfo)
        root.addView(moonRow)

        val stateCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(0xFF1B2A3F.toInt(), dp(18).toFloat())
        }
        stateCard.addView(text(state.swara.name, 24f, if (state.swara == Swara.IDA) 0xFF82B9C8.toInt() else 0xFFE5A06C.toInt(), true))
        stateCard.addView(text(if (state.swara == Swara.IDA) "Left nostril" else "Right nostril", 12f, 0xFFB7C2D0.toInt()))
        stateCard.addView(text(state.tatva.nameHindi + " · " + state.tatva.nameEnglish, 18f, state.tatva.color, true))
        stateCard.addView(text("Tatva changes at " + DateTimeFormatter.ofPattern("HH:mm:ss").withZone(zone).format(state.tatvaEndsAt), 11f, 0xFF9EACC0.toInt()))
        root.addView(stateCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(12) })

        root.addView(text("24 sunrise-aligned Swara periods", 16f, 0xFFE9E5DC.toInt(), true))
        val grid = GridLayout(this).apply { columnCount = 4; rowCount = 6 }
        repeat(24) { index ->
            val swara = if (index % 2 == 0) schedule.firstSwara else SolarWindow.opposite(schedule.firstSwara)
            val start = schedule.sunrise.plusMillis((index * schedule.swaraMillis).toLong())
            val active = index == state.cellIndex
            val cell = TextView(this).apply {
                text = (index + 1).toString() + "\n" +
                    DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(start) + "\n" +
                    (if (swara == Swara.IDA) "IDA" else "PINGALA")
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(if (active) 0xFF101A2B.toInt() else 0xFFE4E8EF.toInt())
                setPadding(dp(3), dp(8), dp(3), dp(8))
                background = rounded(
                    if (active) state.tatva.color else if (swara == Swara.IDA) 0xFF243A50.toInt() else 0xFF3B3040.toInt(),
                    dp(13).toFloat(),
                    if (active) 0xFFFFE6A8.toInt() else 0xFF536176.toInt(),
                    if (active) dp(2) else dp(1)
                )
            }
            grid.addView(cell, GridLayout.LayoutParams().apply {
                width = 0
                height = dp(70)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
        }
        root.addView(grid)

        val sunriseLabel = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm:ss").withZone(zone)
        root.addView(text(
            "Start " + sunriseLabel.format(schedule.sunrise) +
                "\nNext " + sunriseLabel.format(schedule.nextSunrise),
            11f, 0xFF9EACC0.toInt()
        ))
        root.addView(text(locationSource + " · " + String.format("%.3f, %.3f", latitude, longitude), 10f, 0xFF8191A8.toInt()))

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) }
        buttons.addView(Button(this).apply {
            text = "Update location"
            textSize = 11f
            isAllCaps = false
            isSingleLine = true
            maxLines = 1
            minWidth = 0
            setPadding(dp(4), 0, dp(4), 0)
            setOnClickListener {
                if (hasLocationPermission()) { refreshLocationFromDevice(); render() }
                else requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), requestLocationCode)
            }
        }, LinearLayout.LayoutParams(0, dp(56), 1f).apply { marginEnd = dp(5) })
        buttons.addView(Button(this).apply {
            text = "Set wallpaper"
            textSize = 11f
            isAllCaps = false
            isSingleLine = true
            maxLines = 1
            minWidth = 0
            setPadding(dp(4), 0, dp(4), 0)
            setOnClickListener {
                val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                    putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this@MainActivity, SvarWallpaperService::class.java))
                }
                startActivity(intent)
            }
        }, LinearLayout.LayoutParams(0, dp(56), 1f).apply { marginStart = dp(5) })
        root.addView(buttons)
        root.addView(text("Indicative traditional schedule · actual nostril airflow is not measured.", 10f, 0xFF8191A8.toInt()))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Float, strokeColor: Int? = null, strokeWidth: Int = 1): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            if (strokeColor != null) setStroke(strokeWidth, strokeColor)
        }
}

private class MoonGlyphView(context: android.content.Context, private val phase: MoonPhase) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = minOf(width, height) * 0.43f
        val cx = width / 2f
        val cy = height / 2f
        MoonDrawing.draw(canvas, cx, cy, r, phase, paint)
    }
}
