package com.pratham.svarvigyaan

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

enum class Swara { IDA, PINGALA }
enum class Paksha { SHUKLA, KRISHNA }

data class TithiInfo(val paksha: Paksha, val number: Int, val elongationDegrees: Double) {
    private val tithiName: String
        get() = when (number) {
            1 -> "Pratipada"
            2 -> "Dwitiya"
            3 -> "Tritiya"
            4 -> "Chaturthi"
            5 -> "Panchami"
            6 -> "Shashthi"
            7 -> "Saptami"
            8 -> "Ashtami"
            9 -> "Navami"
            10 -> "Dashami"
            11 -> "Ekadashi"
            12 -> "Dwadashi"
            13 -> "Trayodashi"
            14 -> "Chaturdashi"
            else -> if (paksha == Paksha.SHUKLA) "Purnima" else "Amavasya"
        }
    val displayName: String get() = (if (paksha == Paksha.SHUKLA) "Shukla " else "Krishna ") + tithiName
    val groupStart: Int get() = ((number - 1) / 3) * 3 + 1
    val groupEnd: Int get() = (groupStart + 2).coerceAtMost(15)
    val groupLabel: String get() = "$groupStart–$groupEnd"
    val dayInGroup: Int get() = number - groupStart + 1
}

enum class Tatva(val fraction: Double, val color: Int, val nameHindi: String, val nameEnglish: String) {
    // Ordered from the shortest to the longest share of each Swara period.
    AKASHA(4.0 / 60.0, 0xFFAB94D4.toInt(), "आकाश", "Akasha"),
    VAYU(8.0 / 60.0, 0xFF82B9C8.toInt(), "वायु", "Vayu"),
    AGNI(12.0 / 60.0, 0xFFE58A58.toInt(), "अग्नि", "Agni"),
    JALA(16.0 / 60.0, 0xFF6EA7DA.toInt(), "जल", "Jala"),
    PRITHVI(20.0 / 60.0, 0xFFD6B36A.toInt(), "पृथ्वी", "Prithvi")
}

data class MoonPhase(val name: String, val illumination: Double, val elongationDegrees: Double, val waxing: Boolean)
data class LiveState(
    val cellIndex: Int, val swara: Swara, val tatva: Tatva,
    val swaraStartsAt: Instant, val swaraEndsAt: Instant, val tatvaEndsAt: Instant
)

data class SolarWindow(
    val sunriseDate: LocalDate, val sunrise: Instant, val nextSunrise: Instant, val firstSwara: Swara
) {
    val totalMillis: Double get() = Duration.between(sunrise, nextSunrise).toMillis().toDouble()
    val swaraMillis: Double get() = totalMillis / 24.0

    fun stateAt(now: Instant): LiveState {
        val elapsed = Duration.between(sunrise, now).toMillis().toDouble()
        val safeElapsed = elapsed.coerceIn(0.0, totalMillis - 1.0)
        val index = floor(safeElapsed / swaraMillis).toInt().coerceIn(0, 23)
        val withinPeriod = (safeElapsed - index * swaraMillis) / swaraMillis
        var cumulative = 0.0
        var activeTatva = Tatva.AKASHA
        var tatvaEndFraction = 1.0
        for (tatva in Tatva.entries) {
            cumulative += tatva.fraction
            if (withinPeriod < cumulative) {
                activeTatva = tatva
                tatvaEndFraction = cumulative
                break
            }
        }
        val swara = if (index % 2 == 0) firstSwara else opposite(firstSwara)
        val start = sunrise.plusMillis((index * swaraMillis).toLong())
        val end = sunrise.plusMillis(((index + 1) * swaraMillis).toLong())
        val tatvaEnd = sunrise.plusMillis((index * swaraMillis + tatvaEndFraction * swaraMillis).toLong())
        return LiveState(index, swara, activeTatva, start, end, tatvaEnd)
    }

    companion object {
        fun opposite(swara: Swara): Swara = if (swara == Swara.IDA) Swara.PINGALA else Swara.IDA
    }
}

object SunriseCalculator {
    /** NOAA-style approximation using apparent solar zenith 90.833 degrees. */
    fun sunrise(date: LocalDate, latitude: Double, longitude: Double, zone: ZoneId): Instant {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
        val dayOfYear = date.dayOfYear.toDouble()
        val longitudeHour = longitude / 15.0
        val approximateTime = dayOfYear + (6.0 - longitudeHour) / 24.0
        val meanAnomaly = 0.9856 * approximateTime - 3.289
        var trueLongitude = meanAnomaly +
            1.916 * sin(Math.toRadians(meanAnomaly)) +
            0.020 * sin(2.0 * Math.toRadians(meanAnomaly)) + 282.634
        trueLongitude = normalizeDegrees(trueLongitude)
        var rightAscension = Math.toDegrees(kotlin.math.atan(0.91764 * kotlin.math.tan(Math.toRadians(trueLongitude))))
        rightAscension = normalizeDegrees(rightAscension)
        val longitudeQuadrant = floor(trueLongitude / 90.0) * 90.0
        val raQuadrant = floor(rightAscension / 90.0) * 90.0
        rightAscension = (rightAscension + longitudeQuadrant - raQuadrant) / 15.0
        val sinDeclination = 0.39782 * sin(Math.toRadians(trueLongitude))
        val cosDeclination = kotlin.math.cos(kotlin.math.asin(sinDeclination))
        val cosHourAngle = (kotlin.math.cos(Math.toRadians(90.833)) -
            sinDeclination * sin(Math.toRadians(latitude))) /
            (cosDeclination * kotlin.math.cos(Math.toRadians(latitude)))
        require(cosHourAngle in -1.0..1.0) { "Sunrise is undefined at this latitude/date." }
        val hourAngle = (360.0 - Math.toDegrees(acos(cosHourAngle))) / 15.0
        val localMeanTime = hourAngle + rightAscension - 0.06571 * approximateTime - 6.622
        val utcHours = ((localMeanTime - longitudeHour) % 24.0 + 24.0) % 24.0
        val utcNanos = (utcHours * 3_600_000_000_000.0).toLong()
        val utcTime = java.time.LocalTime.ofNanoOfDay(
            utcNanos.coerceIn(0L, 86_399_999_999_999L)
        )
        // UTC sunrise can fall on the previous UTC date for eastern time zones.
        // Select the UTC calendar date that maps back to the requested local date.
        val candidates = listOf(date.minusDays(1), date, date.plusDays(1)).map { utcDate ->
            utcDate.atTime(utcTime).toInstant(ZoneOffset.UTC)
        }
        return candidates.firstOrNull { it.atZone(zone).toLocalDate() == date }
            ?: throw IllegalStateException("Could not map sunrise to the requested local date.")
    }

    private fun normalizeDegrees(value: Double): Double = ((value % 360.0) + 360.0) % 360.0
}

object PanchangCalculator {
    private fun normalizeDegrees(value: Double): Double = ((value % 360.0) + 360.0) % 360.0
    private fun sinDeg(value: Double) = sin(Math.toRadians(value))
    private fun julianDay(instant: Instant): Double =
        instant.epochSecond / 86400.0 + instant.nano / 86_400_000_000_000.0 + 2440587.5

    /** Compact low-precision geocentric Sun/Moon longitude model for phase and approximate Tithi. */
    fun moonPhase(instant: Instant): MoonPhase {
        val jd = julianDay(instant)
        val t = (jd - 2451545.0) / 36525.0
        val sunMeanLongitude = normalizeDegrees(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        val sunMeanAnomaly = normalizeDegrees(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val sunEquation = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sinDeg(sunMeanAnomaly) +
            (0.019993 - 0.000101 * t) * sinDeg(2.0 * sunMeanAnomaly) +
            0.000289 * sinDeg(3.0 * sunMeanAnomaly)
        val omega = 125.04 - 1934.136 * t
        val sunLongitude = normalizeDegrees(sunMeanLongitude + sunEquation - 0.00569 - 0.00478 * sinDeg(omega))
        val d = jd - 2451543.5
        val moonMeanLongitude = 218.316 + 13.176396 * d
        val moonMeanAnomaly = 134.963 + 13.064993 * d
        val sunAnomaly = 357.529 + 0.98560028 * d
        val elongation = 297.850 + 12.190749 * d
        val argumentLatitude = 93.272 + 13.229350 * d
        val moonLongitude = normalizeDegrees(
            moonMeanLongitude +
            6.289 * sinDeg(moonMeanAnomaly) +
            1.274 * sinDeg(2.0 * elongation - moonMeanAnomaly) +
            0.658 * sinDeg(2.0 * elongation) +
            0.214 * sinDeg(2.0 * moonMeanAnomaly) -
            0.186 * sinDeg(sunAnomaly) -
            0.114 * sinDeg(2.0 * argumentLatitude) +
            0.059 * sinDeg(2.0 * elongation - 2.0 * moonMeanAnomaly) +
            0.057 * sinDeg(2.0 * elongation - moonMeanAnomaly - sunAnomaly) +
            0.053 * sinDeg(2.0 * elongation + moonMeanAnomaly) +
            0.046 * sinDeg(2.0 * elongation - sunAnomaly) +
            0.041 * sinDeg(moonMeanAnomaly - sunAnomaly) -
            0.035 * sinDeg(elongation) -
            0.031 * sinDeg(moonMeanAnomaly + sunAnomaly) -
            0.015 * sinDeg(2.0 * argumentLatitude - 2.0 * elongation) +
            0.011 * sinDeg(moonMeanAnomaly - 4.0 * elongation)
        )
        val phaseAngle = normalizeDegrees(moonLongitude - sunLongitude)
        val illumination = ((1.0 - kotlin.math.cos(Math.toRadians(phaseAngle))) / 2.0).coerceIn(0.0, 1.0)
        val age = phaseAngle / 360.0
        val name = when {
            age < 0.025 || age >= 0.975 -> "New Moon"
            age < 0.23 -> "Waxing Crescent"
            age < 0.27 -> "First Quarter"
            age < 0.48 -> "Waxing Gibbous"
            age < 0.52 -> "Full Moon"
            age < 0.73 -> "Waning Gibbous"
            age < 0.77 -> "Last Quarter"
            else -> "Waning Crescent"
        }
        return MoonPhase(name, illumination, phaseAngle, phaseAngle < 180.0)
    }

    fun tithiAt(instant: Instant): TithiInfo {
        val phase = moonPhase(instant)
        val paksha = if (phase.elongationDegrees < 180.0) Paksha.SHUKLA else Paksha.KRISHNA
        val withinPaksha = if (paksha == Paksha.SHUKLA) phase.elongationDegrees else phase.elongationDegrees - 180.0
        val number = (floor(withinPaksha / 12.0).toInt() + 1).coerceIn(1, 15)
        return TithiInfo(paksha, number, phase.elongationDegrees)
    }

    fun firstSwara(tithi: TithiInfo): Swara {
        val block = (tithi.number - 1) / 3
        val evenBlock = block % 2 == 0
        return when (tithi.paksha) {
            Paksha.SHUKLA -> if (evenBlock) Swara.IDA else Swara.PINGALA
            Paksha.KRISHNA -> if (evenBlock) Swara.PINGALA else Swara.IDA
        }
    }
}

object ScheduleFactory {
    fun currentWindow(now: Instant, zone: ZoneId, latitude: Double, longitude: Double): SolarWindow {
        val localDate = now.atZone(zone).toLocalDate()
        val todaySunrise = SunriseCalculator.sunrise(localDate, latitude, longitude, zone)
        val scheduleDate = if (now.isBefore(todaySunrise)) localDate.minusDays(1) else localDate
        val start = SunriseCalculator.sunrise(scheduleDate, latitude, longitude, zone)
        val end = SunriseCalculator.sunrise(scheduleDate.plusDays(1), latitude, longitude, zone)
        val tithi = PanchangCalculator.tithiAt(start)
        return SolarWindow(scheduleDate, start, end, PanchangCalculator.firstSwara(tithi))
    }
}


/** Draws one clipped lunar disc. The shadow is clipped to the moon boundary,
 * so the terminator can never appear as a second overlapping circle. */
object MoonDrawing {
    fun draw(canvas: Canvas, cx: Float, cy: Float, radius: Float, phase: MoonPhase, paint: Paint) {
        val illumination = phase.illumination.coerceIn(0.0, 1.0)
        val separation = shadowSeparationFor(illumination) * radius
        val shadowX = if (phase.waxing) cx - separation else cx + separation
        val clip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
        val saveCount = canvas.save()
        canvas.clipPath(clip)
        paint.style = Paint.Style.FILL
        paint.color = 0xFFE9DDBF.toInt()
        canvas.drawCircle(cx, cy, radius, paint)
        paint.color = 0xFF35445A.toInt()
        canvas.drawCircle(shadowX, cy, radius, paint)
        canvas.restoreToCount(saveCount)
    }

    // For two equal circles, find the shadow-disc offset whose exposed area
    // matches the astronomical illuminated fraction.
    private fun shadowSeparationFor(visibleFraction: Double): Float {
        if (visibleFraction <= 0.0001) return 0f
        if (visibleFraction >= 0.9999) return 2f
        var low = 0.0
        var high = 2.0
        repeat(48) {
            val distance = (low + high) / 2.0
            val halfDistance = distance / 2.0
            val overlap = (2.0 * kotlin.math.acos(halfDistance) -
                0.5 * distance * kotlin.math.sqrt(4.0 - distance * distance)) / Math.PI
            val exposed = 1.0 - overlap
            if (exposed < visibleFraction) low = distance else high = distance
        }
        return ((low + high) / 2.0).toFloat()
    }
}
