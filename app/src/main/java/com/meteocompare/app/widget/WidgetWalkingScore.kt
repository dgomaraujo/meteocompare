package com.meteocompare.app.widget

import kotlin.math.roundToInt

/**
 * Personal build: "is it a good time for a walk?" score (0–10).
 *
 * Starts from 10 and subtracts penalties for heat/cold (apparent temperature),
 * rain, UV and strong wind. Humidity is already reflected in the apparent
 * temperature, so it is not penalised twice.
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
    val feels = input.apparentTempC?.takeIf(Double::isFinite)
        ?: input.tempC?.takeIf(Double::isFinite)
        ?: return null

    var penalty = 0.0

    // Thermal comfort for a brisk walk: ideal apparent temperature 16–26 °C.
    penalty += when {
        feels > 26.0 -> ((feels - 26.0) * 0.6).coerceAtMost(6.0)
        feels < 16.0 -> ((16.0 - feels) * 0.4).coerceAtMost(4.0)
        else -> 0.0
    }

    // Rain: amount first, otherwise probability.
    val mm = input.precipMm?.takeIf(Double::isFinite) ?: 0.0
    val probability = input.precipProbabilityPct ?: 0
    penalty += when {
        mm >= 2.0 -> 6.0
        mm >= 0.5 -> 4.0
        mm >= 0.1 -> 2.0
        probability >= 70 -> 3.0
        probability >= 40 -> 1.5
        probability >= 20 -> 0.5
        else -> 0.0
    }

    // UV (WHO scale).
    val uv = input.uvIndex?.takeIf(Double::isFinite) ?: 0.0
    penalty += when {
        uv >= 11.0 -> 5.0
        uv >= 8.0 -> 4.0
        uv >= 6.0 -> 2.5
        uv >= 3.0 -> 1.0
        else -> 0.0
    }

    // Wind.
    val wind = input.windKmh?.takeIf(Double::isFinite) ?: 0.0
    penalty += when {
        wind >= 40.0 -> 2.0
        wind >= 28.0 -> 1.0
        else -> 0.0
    }

    return (10.0 - penalty).roundToInt().coerceIn(0, 10)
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
internal fun humidityLevel(percent: Int): IndicatorLevel = when {
    percent <= 20 -> IndicatorLevel.BAD
    percent <= 30 -> IndicatorLevel.POOR
    percent < 40 -> IndicatorLevel.FAIR
    percent <= 70 -> IndicatorLevel.GOOD
    percent <= 85 -> IndicatorLevel.FAIR
    else -> IndicatorLevel.POOR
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

internal enum class OutdoorLimit { HEAT, COLD, RAIN, UV, WIND }

/** The factor that takes the most points off this hour, when it matters (≥ 1 point). */
internal fun mainOutdoorLimit(input: WalkingHourInput): OutdoorLimit? {
    val feels = input.apparentTempC?.takeIf(Double::isFinite) ?: input.tempC?.takeIf(Double::isFinite)
    val mm = input.precipMm?.takeIf(Double::isFinite) ?: 0.0
    val probability = input.precipProbabilityPct ?: 0
    val uv = input.uvIndex?.takeIf(Double::isFinite) ?: 0.0
    val wind = input.windKmh?.takeIf(Double::isFinite) ?: 0.0
    val penalties = mapOf(
        OutdoorLimit.HEAT to (feels?.let { if (it > 26.0) ((it - 26.0) * 0.6).coerceAtMost(6.0) else 0.0 } ?: 0.0),
        OutdoorLimit.COLD to (feels?.let { if (it < 16.0) ((16.0 - it) * 0.4).coerceAtMost(4.0) else 0.0 } ?: 0.0),
        OutdoorLimit.RAIN to when {
            mm >= 2.0 -> 6.0; mm >= 0.5 -> 4.0; mm >= 0.1 -> 2.0
            probability >= 70 -> 3.0; probability >= 40 -> 1.5; else -> 0.0
        },
        OutdoorLimit.UV to when {
            uv >= 11.0 -> 5.0; uv >= 8.0 -> 4.0; uv >= 6.0 -> 2.5; uv >= 3.0 -> 1.0; else -> 0.0
        },
        OutdoorLimit.WIND to when { wind >= 40.0 -> 2.0; wind >= 28.0 -> 1.0; else -> 0.0 }
    )
    val worst = penalties.maxByOrNull { it.value } ?: return null
    return worst.key.takeIf { worst.value >= 1.0 }
}

private fun isRainyHour(input: WalkingHourInput): Boolean =
    (input.precipMm ?: 0.0) >= 0.1 || (input.precipProbabilityPct ?: 0) >= 40

private const val GOOD_OUTDOOR_SCORE = 7

/**
 * One short phrase (≤ ~30 characters) about going out in the next 12 hours:
 * rain now or soon, a good stretch ending, or why now is poor and when it improves.
 * Index 0 of every list is the current hour.
 */
internal fun outdoorTip(
    inputs: List<WalkingHourInput>,
    scores: List<Int?>,
    times: List<java.time.ZonedDateTime>
): String? {
    val n = minOf(inputs.size, scores.size, times.size)
    if (n == 0 || scores[0] == null) return null
    val today = times[0].toLocalDate()
    fun daylight(i: Int) = times[i].hour in WALKING_FIRST_HOUR..WALKING_LAST_HOUR
    fun good(i: Int) = (scores[i] ?: 0) >= GOOD_OUTDOOR_SCORE && !isRainyHour(inputs[i])
    fun label(time: java.time.ZonedDateTime) = "${time.hour}h"
    fun day(i: Int) = if (times[i].toLocalDate() != today) "amanhã " else ""

    /** First good daylight stretch starting at or after [from]: "16h–19h" (end = hour it stops). */
    fun window(from: Int): String? {
        val start = (from until n).firstOrNull { daylight(it) && good(it) } ?: return null
        var last = start
        while (last + 1 < n && daylight(last + 1) && good(last + 1)) last++
        val endTime = times[last].plusHours(1)
        return "${day(start)}${label(times[start])}–${label(endTime)}"
    }

    // 1. Raining now.
    if (isRainyHour(inputs[0])) {
        val stop = (1 until n).firstOrNull { !isRainyHour(inputs[it]) }
        return if (stop != null) "chuva agora · para ~${day(stop)}${label(times[stop])}" else "chuva nas próximas horas"
    }
    // 2. Night: point to the next good stretch.
    if (!daylight(0)) {
        return window(1)?.let { "melhor $it" }
    }
    // 3. Rain within the next 3 hours.
    val rainSoon = (1..3).firstOrNull { it < n && isRainyHour(inputs[it]) }
    if (rainSoon != null) return "chuva às ${label(times[rainSoon])} · saia antes"
    // 4. Good now: say until when.
    if (good(0)) {
        val end = (1 until n).firstOrNull { !daylight(it) || !good(it) }
        return when {
            end == null -> "bom para sair nas próximas horas"
            // The stretch only ends because night starts, not because the weather worsens.
            !daylight(end) -> "bom para sair agora"
            else -> "bom para sair até ${day(end)}${label(times[end])}"
        }
    }
    // 5. Poor now: reason and next good stretch.
    val reason = when (mainOutdoorLimit(inputs[0])) {
        OutdoorLimit.HEAT -> "calor"
        OutdoorLimit.UV -> "sol forte"
        OutdoorLimit.WIND -> "vento forte"
        OutdoorLimit.COLD -> "frio"
        OutdoorLimit.RAIN -> "chuva"
        null -> null
    }
    window(1)?.let { return listOfNotNull(reason, "melhor $it").joinToString(" · ") }
    val best = bestWalkingIndex(scores, times.map { it.hour })
    if (best != null && best > 0 && (scores[best] ?: 0) > (scores[0] ?: 0)) {
        return listOfNotNull(reason, "menos ruim às ${day(best)}${label(times[best])}").joinToString(" · ")
    }
    return reason?.let { "$it nas próximas horas" }
}
