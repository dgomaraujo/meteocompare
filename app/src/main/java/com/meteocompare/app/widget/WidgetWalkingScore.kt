package com.meteocompare.app.widget

import kotlin.math.roundToInt

/**
 * Personal build: thermal-comfort score (0–10), calibrated for Natal/RN.
 *
 * Starts from 10 and subtracts points for heat/cold (apparent temperature) and
 * UV; the wind adds or subtracts points (the more ventilated, the better).
 * Rain is not counted: in Natal it usually cools the air. Humidity is already
 * reflected in the apparent temperature, so it is not penalised twice.
 */
internal data class WalkingHourInput(
    val apparentTempC: Double?,
    val tempC: Double?,
    val precipMm: Double?,
    val precipProbabilityPct: Int?,
    val uvIndex: Double?,
    val windKmh: Double?
)

internal fun walkingScore(input: WalkingHourInput): Int? {
    val penalties = comfortPenalties(input) ?: return null
    return (10.0 - penalties.values.sum()).roundToInt().coerceIn(0, 10)
}

/**
 * Points taken off the 10-point thermal-comfort score (negative = bonus).
 *
 * Heat follows the UTCI heat-stress bands (moderate 26–32, strong 32–38,
 * very strong 38–46 °C) with +1 °C of acclimatisation for a hot-humid city:
 *   ≤ 27° → 0 · 27–32° → 0.6/° (−3 at 32°) · 32–38° → 0.83/° (−8 at 38°) · 38–40° → 1/° (−10 at 40°).
 * UV: 3–5 −0.5 · 6–7 −1 · 8–10 −2 · ≥ 11 −3.
 * Wind: see [windPenalty]. Rain is not part of the score.
 */
internal fun comfortPenalties(input: WalkingHourInput): Map<OutdoorLimit, Double>? {
    val feels = input.apparentTempC?.takeIf(Double::isFinite)
        ?: input.tempC?.takeIf(Double::isFinite)
        ?: return null
    val heat = when {
        feels <= 27.0 -> 0.0
        feels <= 32.0 -> (feels - 27.0) * 0.6
        feels <= 38.0 -> 3.0 + (feels - 32.0) * (5.0 / 6.0)
        else -> (8.0 + (feels - 38.0)).coerceAtMost(10.0)
    }
    val cold = if (feels < 16.0) ((16.0 - feels) * 0.4).coerceAtMost(4.0) else 0.0
    val uvIndex = input.uvIndex?.takeIf(Double::isFinite) ?: 0.0
    val uv = when {
        uvIndex >= 11.0 -> 3.0
        uvIndex >= 8.0 -> 2.0
        uvIndex >= 6.0 -> 1.0
        uvIndex >= 3.0 -> 0.5
        else -> 0.0
    }
    // Unknown wind is neutral (never treated as still air).
    val wind = input.windKmh?.takeIf(Double::isFinite)?.let { windPenalty(it, feels) } ?: 0.0
    return mapOf(
        OutdoorLimit.HEAT to heat,
        OutdoorLimit.COLD to cold,
        OutdoorLimit.UV to uv,
        OutdoorLimit.WIND to wind
    )
}

/**
 * Wind: the more ventilated, the better. Above 30° of apparent temperature the
 * body cools almost only by sweating, which needs moving air, so weak wind
 * weighs more. Values as shown on screen (whole km/h and degrees); the table
 * is in score points (− loses, + gains).
 *
 *   km/h      sensação ≤ 29°   sensação ≥ 30°
 *   < 6            −2              −3.5
 *   6–11           −1              −2.5
 *   12–15           0              −1
 *   16–19           0               0
 *   20–24          +1              +1
 *   25–29          +1.5            +1.5
 *   30–44          +2              +2
 *   ≥ 45            0 (strong wind is no longer pleasant)
 *
 * Returns points taken off (negative = bonus).
 */
internal fun windPenalty(windKmh: Double, apparentTempC: Double): Double {
    val kmh = windKmh.roundToInt()
    val hot = apparentTempC.roundToInt() >= 30
    return when {
        kmh >= 45 -> 0.0
        kmh >= 30 -> -2.0
        kmh >= 25 -> -1.5
        kmh >= 20 -> -1.0
        kmh >= 16 -> 0.0
        kmh >= 12 -> if (hot) 1.0 else 0.0
        kmh >= 6 -> if (hot) 2.5 else 1.0
        else -> if (hot) 3.5 else 2.0
    }
}

/** Hours (local) considered for the "best time to walk" suggestion. */
internal const val WALKING_FIRST_HOUR = 5
internal const val WALKING_LAST_HOUR = 21

/**
 * Returns the index of the best hour among [scores] whose local hour is within
 * [WALKING_FIRST_HOUR]..[WALKING_LAST_HOUR]. Ties keep the earliest hour.
 */
internal fun bestWalkingIndex(scores: List<Int?>, localHours: List<Int>): Int? {
    var bestIndex: Int? = null
    var bestScore = -1
    scores.forEachIndexed { index, score ->
        val hour = localHours.getOrNull(index) ?: return@forEachIndexed
        if (score == null || hour !in WALKING_FIRST_HOUR..WALKING_LAST_HOUR) return@forEachIndexed
        if (score > bestScore) {
            bestScore = score
            bestIndex = index
        }
    }
    return bestIndex
}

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
internal enum class IndicatorLevel { GOOD, FAIR, POOR, BAD, EXTREME }

/** UV: WHO categories. */
internal fun uvLevel(uv: Double): IndicatorLevel = when (UvCategory.of(uv)) {
    UvCategory.LOW -> IndicatorLevel.GOOD
    UvCategory.MODERATE -> IndicatorLevel.FAIR
    UvCategory.HIGH -> IndicatorLevel.POOR
    UvCategory.VERY_HIGH -> IndicatorLevel.BAD
    UvCategory.EXTREME -> IndicatorLevel.EXTREME
}

/** Relative humidity: 40–70 % comfortable, drier or more humid gets warmer colours. */
/**
 * Relative humidity: only dry air has a direct effect on the body (mucosa, eyes,
 * airways). High humidity matters only with heat, and that is already in the
 * apparent temperature, so it stays green.
 */
internal fun humidityLevel(percent: Int): IndicatorLevel = when {
    percent <= 20 -> IndicatorLevel.BAD
    percent <= 30 -> IndicatorLevel.POOR
    percent < 40 -> IndicatorLevel.FAIR
    else -> IndicatorLevel.GOOD
}

/** Walking score 0–10. */
internal fun walkingLevel(score: Int): IndicatorLevel = when {
    score >= 8 -> IndicatorLevel.GOOD
    score >= 6 -> IndicatorLevel.FAIR
    score >= 4 -> IndicatorLevel.POOR
    else -> IndicatorLevel.BAD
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

internal enum class OutdoorLimit { HEAT, COLD, UV, WIND }

/** The factor that takes the most points off this hour, when it matters (≥ 1 point; bonuses never count). */
internal fun mainOutdoorLimit(input: WalkingHourInput): OutdoorLimit? {
    val penalties = comfortPenalties(input) ?: return null
    val worst = penalties.maxByOrNull { it.value } ?: return null
    return worst.key.takeIf { worst.value >= 1.0 }
}

private fun isRainyHour(input: WalkingHourInput): Boolean =
    (input.precipMm ?: 0.0) >= 0.1 || (input.precipProbabilityPct ?: 0) >= 40

private const val GOOD_OUTDOOR_SCORE = 7

private fun limitLabel(limit: OutdoorLimit?): String? = when (limit) {
    OutdoorLimit.HEAT -> "calor intenso"
    OutdoorLimit.UV -> "sol intenso"
    OutdoorLimit.WIND -> "ar parado"
    OutdoorLimit.COLD -> "frio"
    null -> null
}

/** "às 9h", "à 1h", "à 0h". */
private fun atHour(hour: Int): String = when (hour) { 0, 1 -> "à ${hour}h"; else -> "às ${hour}h" }
/** "das 16h", "da 1h". */
private fun fromHour(hour: Int): String = when (hour) { 0, 1 -> "da ${hour}h"; else -> "das ${hour}h" }
/** "as 9h", "a 1h" (used after "até"). */
private fun untilHour(hour: Int): String = when (hour) { 0, 1 -> "a ${hour}h"; else -> "as ${hour}h" }

/**
 * Formal one-line tip about thermal comfort and rain in the next 12 hours,
 * always with an exact (whole) hour. Index 0 of every list is the current hour.
 *
 *  - Chuva prevista até as 2h / Chuva persistente até as 9h
 *  - Chuva entre 23h e 2h / Chuva a partir das 22h
 *  - Piora às 9h · sol intenso / Estável até as 9h
 *  - Melhora a partir das 16h / Sem melhora até as 9h · calor intenso
 */
internal fun outdoorTip(
    inputs: List<WalkingHourInput>,
    scores: List<Int?>,
    times: List<java.time.ZonedDateTime>
): String? {
    val n = minOf(inputs.size, scores.size, times.size)
    if (n == 0 || scores[0] == null) return null
    fun hour(i: Int) = times[i].hour
    val horizonEnd = times[n - 1].plusHours(1).hour
    fun rainy(i: Int) = isRainyHour(inputs[i])
    fun score(i: Int) = scores[i] ?: 0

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
    // 3. Thermal comfort: when it changes, and why it gets worse.
    if (score(0) >= GOOD_OUTDOOR_SCORE) {
        val drop = (1 until n).firstOrNull { score(it) < GOOD_OUTDOOR_SCORE }
            ?: return "Estável até ${untilHour(horizonEnd)}"
        return listOfNotNull("Piora ${atHour(hour(drop))}", limitLabel(mainOutdoorLimit(inputs[drop])))
            .joinToString(" · ")
    }
    val rise = (1 until n).firstOrNull { score(it) >= GOOD_OUTDOOR_SCORE }
    return if (rise != null) "Melhora a partir ${fromHour(hour(rise))}"
    else listOfNotNull("Sem melhora até ${untilHour(horizonEnd)}", limitLabel(mainOutdoorLimit(inputs[0])))
        .joinToString(" · ")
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
