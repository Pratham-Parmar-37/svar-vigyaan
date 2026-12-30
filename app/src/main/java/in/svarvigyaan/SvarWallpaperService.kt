package com.pratham.svarvigyaan

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SvarWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = SvarEngine()

    inner class SvarEngine : Engine() {
        private var visible = false
        private val handler = android.os.Handler(android.os.Looper.getMainLooper())
        private val refreshTask = object : Runnable {
            override fun run() {
                drawFrame()
                if (visible) handler.postDelayed(this, 60_000L)
            }
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            handler.removeCallbacks(refreshTask)
            if (isVisible) handler.post(refreshTask)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(refreshTask)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            handler.removeCallbacks(refreshTask)
            super.onDestroy()
        }

        private fun drawFrame() {
            var canvas: Canvas? = null
            try {
                canvas = surfaceHolder.lockCanvas() ?: return
                val width = canvas.width.toFloat()
                val height = canvas.height.toFloat()
                canvas.drawColor(0xFF101A2B.toInt())

                val zone = ZoneId.systemDefault()
                val now = Instant.now()
                val prefs = getSharedPreferences("svar_location", MODE_PRIVATE)
                val latitude = prefs.getFloat("latitude", 19.0760f).toDouble()
                val longitude = prefs.getFloat("longitude", 72.8777f).toDouble()
                val schedule = ScheduleFactory.currentWindow(now, zone, latitude, longitude)
                val state = schedule.stateAt(now)
                val moon = PanchangCalculator.moonPhase(now)
                val currentTithi = PanchangCalculator.tithiAt(now)

                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
                paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                paint.textSize = width * 0.036f
                paint.color = 0xFF9EACC0.toInt()
                canvas.drawText(DateTimeFormatter.ofPattern("EEEE  ·  d MMMM yyyy").withZone(zone).format(now), width / 2f, height * 0.075f, paint)

                paint.textSize = width * 0.068f
                paint.color = 0xFFF1EBDD.toInt()
                canvas.drawText(DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(now), width / 2f, height * 0.145f, paint)

                drawMoon(canvas, width * 0.82f, height * 0.195f, width * 0.042f, moon, paint)
                paint.textSize = width * 0.034f
                paint.color = 0xFFE0C997.toInt()
                canvas.drawText(moon.name + "  ·  " + (moon.illumination * 100).toInt() + "% illuminated", width / 2f, height * 0.205f, paint)

                paint.textSize = width * 0.030f
                paint.color = 0xFFE0C997.toInt()
                canvas.drawText(
                    "Current Tithi  ·  " + currentTithi.displayName,
                    width / 2f, height * 0.245f, paint
                )

                paint.textSize = width * 0.030f
                canvas.drawText(
                    "Group " + currentTithi.groupLabel +
                        "  ·  Day " + currentTithi.number +
                        "  ·  " + PanchangCalculator.firstSwara(currentTithi).name,
                    width / 2f, height * 0.278f, paint
                )

                paint.textSize = width * 0.050f
                paint.color = state.tatva.color
                val nostril = if (state.swara == Swara.IDA) "Left nostril" else "Right nostril"
                canvas.drawText(state.swara.name + "  ·  " + state.tatva.nameEnglish + "  ·  " + nostril, width / 2f, height * 0.315f, paint)

                // Show the end of the currently active Tatva, matching the app preview.
                paint.textSize = width * 0.027f
                paint.color = 0xFFB8C5D6.toInt()
                val tatvaChangeTime = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(zone)
                    .format(state.tatvaEndsAt)
                canvas.drawText("Tatva changes at " + tatvaChangeTime, width / 2f, height * 0.348f, paint)

                paint.textSize = width * 0.024f
                paint.color = 0xFF9EACC0.toInt()
                val sunriseLabel = DateTimeFormatter.ofPattern("EEE d MMM HH:mm:ss").withZone(zone)
                val sunriseText = "Sunrise " + sunriseLabel.format(schedule.sunrise) +
                    "  ·  Next " + sunriseLabel.format(schedule.nextSunrise)
                canvas.drawText(sunriseText, width / 2f, height * 0.372f, paint)

                val margin = width * 0.055f
                val gapX = width * 0.016f
                val gapY = height * 0.009f
                val cellTop = height * 0.395f
                val cellWidth = (width - 2f * margin - 3f * gapX) / 4f
                val cellHeight = height * 0.073f
                val timeFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(zone)

                repeat(24) { index ->
                    val x = margin + (index % 4) * (cellWidth + gapX)
                    val y = cellTop + (index / 4) * (cellHeight + gapY)
                    val swara = if (index % 2 == 0) schedule.firstSwara else SolarWindow.opposite(schedule.firstSwara)
                    val active = index == state.cellIndex
                    val from = schedule.sunrise.plusMillis((index * schedule.swaraMillis).toLong())
                    val rect = RectF(x, y, x + cellWidth, y + cellHeight)

                    paint.color = if (active) state.tatva.color else if (swara == Swara.IDA) 0xFF243A50.toInt() else 0xFF3B3040.toInt()
                    canvas.drawRoundRect(rect, width * 0.016f, width * 0.016f, paint)
                    if (active) {
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = width * 0.004f
                        paint.color = 0xFFFFE6A8.toInt()
                        canvas.drawRoundRect(rect, width * 0.016f, width * 0.016f, paint)
                        paint.style = Paint.Style.FILL
                    }

                    paint.color = if (active) 0xFF101A2B.toInt() else 0xFFE4E8EF.toInt()
                    paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    paint.textSize = width * 0.025f
                    canvas.drawText((index + 1).toString(), x + cellWidth / 2f, y + cellHeight * 0.29f, paint)
                    paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    paint.textSize = width * 0.028f
                    canvas.drawText(timeFormat.format(from), x + cellWidth / 2f, y + cellHeight * 0.57f, paint)
                    paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    paint.textSize = width * 0.025f
                    canvas.drawText(if (swara == Swara.IDA) "IDA" else "PINGALA", x + cellWidth / 2f, y + cellHeight * 0.82f, paint)
                }

                paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                paint.textSize = width * 0.025f
                paint.color = 0xFF9EACC0.toInt()
                canvas.drawText("PRITHVI   ·   JALA   ·   AGNI   ·   VAYU   ·   AKASHA", width / 2f, height * 0.925f, paint)
                paint.textSize = width * 0.022f
                canvas.drawText("Sunrise-anchored traditional schedule  ·  Actual airflow is not sensed", width / 2f, height * 0.950f, paint)
            } catch (_: Exception) {
                // Keep the wallpaper surface alive if a location/date produces an unsupported sunrise.
            } finally {
                if (canvas != null) surfaceHolder.unlockCanvasAndPost(canvas)
            }
        }

        private fun drawMoon(canvas: Canvas, cx: Float, cy: Float, radius: Float, phase: MoonPhase, paint: Paint) {
            MoonDrawing.draw(canvas, cx, cy, radius, phase, paint)
        }
    }
}
