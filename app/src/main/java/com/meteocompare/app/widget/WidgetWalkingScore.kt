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
