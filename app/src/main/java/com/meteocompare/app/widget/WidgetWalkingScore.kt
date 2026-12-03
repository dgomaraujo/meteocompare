package com.meteocompare.app.widget

import kotlin.math.roundToInt

/**
 * Personal build: one hour of the next 12 h, used for the thermal-comfort class
 * and the rain tips of the guide line.
 */
internal data class WalkingHourInput(
    val apparentTempC: Double?,
    val tempC: Double?,
    val precipMm: Double?,
    val precipProbabilityPct: Int?,
    val uvIndex: Double?,
    val windKmh: Double?
)

// ─── Personal build: thermal-comfort classes ────────────────────────────

/**
 * Thermal comfort classified by the apparent temperature shown on the widget
 * (Open-Meteo, Steadman: air temperature, humidity, wind and strong sun).
 *
 * Limits adapted from field calibrations for hot-humid climates (Taiwan PET:
 * comfortable 26–30 °C; João Pessoa: comfort votes with 27–30 °C of air), the
 * UTCI heat-stress bands (32 / 38 / 46 °C) and the NWS heat-index categories.
 *
 *   ≤ 17° Frio · 18–21° Fresco · 22–29° Confortável · 30–33° Calor moderado ·
 *   34–37° Calor forte · 38–45° Calor muito forte · ≥ 46° Calor extremo
 */
internal enum class ComfortClass(val label: String, val level: IndicatorLevel) {
    COLD("Frio", IndicatorLevel.COLD),
    COOL("Fresco", IndicatorLevel.COOL),
    COMFORTABLE("Confortável", IndicatorLevel.GOOD),
    WARM("Calor moderado", IndicatorLevel.FAIR),
    HOT("Calor forte", IndicatorLevel.POOR),
    VERY_HOT("Calor muito forte", IndicatorLevel.BAD),
    EXTREME("Calor extremo", IndicatorLevel.EXTREME)
}

/**
 * Apparent temperature used for the class. In dry heat (air above 34°) the
 * formula still treats wind as cooling, while hot wind actually heats the
 * body, so the class never goes below the air temperature there.
 */
internal fun comfortSensation(apparentTempC: Double?, airTempC: Double?): Double? {
    val air = airTempC?.takeIf(Double::isFinite)
    val feels = apparentTempC?.takeIf(Double::isFinite) ?: air ?: return null
    return if (air != null && air > 34.0) maxOf(feels, air) else feels
}

/** Class of the whole degree shown on screen ("Sensação de 30°" → Calor moderado). */
internal fun comfortClassOf(apparentTempC: Double?, airTempC: Double?): ComfortClass? {
    val shown = comfortSensation(apparentTempC, airTempC)?.roundToInt() ?: return null
    return when {
        shown <= 17 -> ComfortClass.COLD
        shown <= 21 -> ComfortClass.COOL
        shown <= 29 -> ComfortClass.COMFORTABLE
        shown <= 33 -> ComfortClass.WARM
        shown <= 37 -> ComfortClass.HOT
        shown <= 45 -> ComfortClass.VERY_HOT
        else -> ComfortClass.EXTREME
    }
}

internal fun comfortClassOf(input: WalkingHourInput): ComfortClass? =
    comfortClassOf(input.apparentTempC, input.tempC)

/** WHO UV categories, Portuguese labels. */
internal enum class UvCategory(val label: String) {
    LOW("baixo"),
    MODERATE("moderado"),
    HIGH("alto"),
    VERY_HIGH("muito alto"),
    EXTREME("extremo");

    companion object {
        fun of(uv: Double): UvCategory = when {
            uv >= 11.0 -> EXTREME
            uv >= 8.0 -> VERY_HIGH
            uv >= 6.0 -> HIGH
            uv >= 3.0 -> MODERATE
            else -> LOW
        }
    }
}

// ─── Personal build: shared colour scale and small text helpers ─────────

/**
 * One colour scale for every indicator: GOOD (green), FAIR (yellow),
 * POOR (orange), BAD (red) and EXTREME (purple, UV only).
 */
internal enum class IndicatorLevel { COLD, COOL, GOOD, FAIR, POOR, BAD, EXTREME }

/** UV: WHO categories. */
internal fun uvLevel(uv: Double): IndicatorLevel = when (UvCategory.of(uv)) {
    UvCategory.LOW -> IndicatorLevel.GOOD
    UvCategory.MODERATE -> IndicatorLevel.FAIR
    UvCategory.HIGH -> IndicatorLevel.POOR
    UvCategory.VERY_HIGH -> IndicatorLevel.BAD
    UvCategory.EXTREME -> IndicatorLevel.EXTREME
}

/**
 * Relative humidity, by human-health studies:
 *  - 40–70 %: ideal. Airborne bacteria and viruses survive least and
 *    respiratory infections are lowest (Arundel/Sterling et al., 1986).
 *  - 31–39 %: dry for eyes and airways; about 40 % is better than below 30 %
 *    (Wolkoff & Kjærgaard, 2007; Wolkoff, 2018).
 *  - 21–30 % atenção · 12–20 % alerta · below 12 % emergência (CEPAGRI/Unicamp
 *    scale used by Defesa Civil in Brazil).
 *  - above 70 %: humid; mites and fungi thrive (Arundel et al.). Its effect on
 *    heat is already in the apparent temperature, so it stops at yellow.
 */
internal fun humidityLevel(percent: Int): IndicatorLevel = when {
    percent < 12 -> IndicatorLevel.EXTREME
    percent <= 20 -> IndicatorLevel.BAD
    percent <= 30 -> IndicatorLevel.POOR
    percent < 40 -> IndicatorLevel.FAIR
    percent <= 70 -> IndicatorLevel.GOOD
    else -> IndicatorLevel.FAIR
}

/**
 * Arrow showing where the wind is blowing TO (wind from SE → ↖).
 * [directionDegrees] is the meteorological direction the wind comes FROM.
 */
internal fun windArrow(directionDegrees: Int?): String? {
    val from = directionDegrees?.takeIf { it in 0..360 } ?: return null
    val towards = (from + 180) % 360
    val index = ((towards + 22.5) / 45.0).toInt() % 8
    return WIND_ARROWS[index]
}

private val WIND_ARROWS = listOf("↑", "↗", "→", "↘", "↓", "↙", "←", "↖")

/** Current condition in Brazilian Portuguese. */
internal fun conditionLabelPt(
    condition: com.meteocompare.app.domain.model.WeatherCondition?,
    isNight: Boolean
): String? = when (condition) {
    null -> null
    com.meteocompare.app.domain.model.WeatherCondition.CLEAR -> if (isNight) "Céu limpo" else "Ensolarado"
    com.meteocompare.app.domain.model.WeatherCondition.MAINLY_CLEAR -> "Poucas nuvens"
    com.meteocompare.app.domain.model.WeatherCondition.PARTLY_CLOUDY -> "Parcialmente nublado"
    com.meteocompare.app.domain.model.WeatherCondition.VEILED -> "Nuvens altas"
    com.meteocompare.app.domain.model.WeatherCondition.OVERCAST -> "Nublado"
    com.meteocompare.app.domain.model.WeatherCondition.FOG -> "Neblina"
    com.meteocompare.app.domain.model.WeatherCondition.DRIZZLE -> "Garoa"
    com.meteocompare.app.domain.model.WeatherCondition.RAIN -> "Chuva"
    com.meteocompare.app.domain.model.WeatherCondition.FREEZING_RAIN -> "Chuva congelante"
    com.meteocompare.app.domain.model.WeatherCondition.SNOW -> "Neve"
    com.meteocompare.app.domain.model.WeatherCondition.RAIN_SHOWERS -> "Pancadas de chuva"
    com.meteocompare.app.domain.model.WeatherCondition.SNOW_SHOWERS -> "Pancadas de neve"
    com.meteocompare.app.domain.model.WeatherCondition.THUNDERSTORM -> "Trovoadas"
    com.meteocompare.app.domain.model.WeatherCondition.UNKNOWN -> null
}

// ─── Personal build: short outdoor tip for the next 12 hours ────────────

private fun isRainyHour(input: WalkingHourInput): Boolean =
    (input.precipMm ?: 0.0) >= 0.1 || (input.precipProbabilityPct ?: 0) >= 40

/** "às 9h", "à 1h", "à 0h". */
private fun atHour(hour: Int): String = when (hour) { 0, 1 -> "à ${hour}h"; else -> "às ${hour}h" }
/** "das 16h", "da 1h". */
private fun fromHour(hour: Int): String = when (hour) { 0, 1 -> "da ${hour}h"; else -> "das ${hour}h" }
/** "as 9h", "a 1h" (used after "até"). */
private fun untilHour(hour: Int): String = when (hour) { 0, 1 -> "a ${hour}h"; else -> "as ${hour}h" }

/**
 * Formal one-line tip about rain and thermal comfort in the next 12 hours,
 * always with an exact (whole) hour. Index 0 of every list is the current hour.
 *
 *  - Chuva prevista até as 2h / Chuva persistente até as 9h
 *  - Chuva entre 23h e 2h / Chuva a partir das 22h
 *  - Calor forte das 10h às 15h / Confortável a partir das 18h
 *  - Confortável nas próximas 12 h
 */
internal fun outdoorTip(
    inputs: List<WalkingHourInput>,
    classes: List<ComfortClass?>,
    times: List<java.time.ZonedDateTime>
): String? {
    val n = minOf(inputs.size, classes.size, times.size)
    if (n == 0) return null
    fun hour(i: Int) = times[i].hour
    val horizonEnd = times[n - 1].plusHours(1).hour
    fun rainy(i: Int) = isRainyHour(inputs[i])

    // 1. Raining now.
    if (rainy(0)) {
        val stop = (1 until n).firstOrNull { !rainy(it) }
        return if (stop != null) "Chuva prevista até ${untilHour(hour(stop))}"
        else "Chuva persistente até ${untilHour(horizonEnd)}"
    }
    // 2. Rain starting within the next 3 hours.
    val start = (1..3).firstOrNull { it < n && rainy(it) }
    if (start != null) {
        val end = (start + 1 until n).firstOrNull { !rainy(it) }
        return if (end != null) "Chuva entre ${hour(start)}h e ${hour(end)}h"
        else "Chuva a partir ${fromHour(hour(start))}"
    }
    // 3. Thermal comfort: the next change of class, with its time window.
    val now = classes[0] ?: return null
    val change = (1 until n).firstOrNull { classes[it] != null && classes[it] != now }
        ?: return "${now.label} nas próximas 12 h"
    val next = classes[change] ?: return null
    val back = (change + 1 until n).firstOrNull { classes[it] != null && classes[it] != next }
    return if (back != null) "${next.label} ${fromHour(hour(change))} ${atHour(hour(back))}"
    else "${next.label} a partir ${fromHour(hour(change))}"
}

// ─── Personal build: next sunrise / sunset ───────────────────────────────

/**
 * Next sunrise or sunset after [now], from Open-Meteo's daily data, with the
 * local NOAA calculation as fallback. Returns e.g. "☀︎↑ 5h03" or "☀︎↓ 17h28".
 */
internal fun nextSunEventLabel(
    forecast: com.meteocompare.app.domain.model.CityForecast,
    now: java.time.Instant,
    zone: java.time.ZoneId
): String? {
    val fromApi = forecast.seriesByModel.values.asSequence()
        .map { series ->
            series.daily.sunrise.filterNotNull().map { true to it } +
                series.daily.sunset.filterNotNull().map { false to it }
        }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
    val events = fromApi.ifEmpty {
        val today = now.atZone(zone).toLocalDate()
        listOf(today, today.plusDays(1)).flatMap { date ->
            val times = com.meteocompare.app.domain.util.SolarTimes.compute(
                latitude = forecast.city.latitude,
                longitude = forecast.city.longitude,
                date = date,
                zone = zone
            )
            listOfNotNull(
                times.sunrise?.let { true to date.atTime(it).atZone(zone).toInstant() },
                times.sunset?.let { false to date.atTime(it).atZone(zone).toInstant() }
            )
        }
    }
    val next = events.filter { it.second.isAfter(now) }.minByOrNull { it.second } ?: return null
    val local = next.second.atZone(zone)
    val arrow = if (next.first) "↑" else "↓"
    return "☀︎$arrow ${local.hour}h${"%02d".format(local.minute)}"
}
