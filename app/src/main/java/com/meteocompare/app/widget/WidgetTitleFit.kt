package com.meteocompare.app.widget

import android.graphics.Paint
import android.graphics.Typeface

/**
 * Personal build: the condition always follows the city on the same header
 * line ("Natal · Parcialmente nublado"). When it does not fit, the widget
 * abbreviates, stopping as soon as it fits:
 *   1. everything in full;
 *   2. short condition ("Parc. nublado", "Pancadas");
 *   3. short city ("Jd. do Seridó", "S. José de Mipibu");
 *   4. both short;
 *   5. otherwise the end is cut with "…" by the text view.
 */
internal enum class TextWeight { NORMAL, MEDIUM, BOLD }

/** Approximate on-screen width in dp of a one-line text at [effectiveSp] (sp already scaled). */
internal fun textWidthDp(text: String, effectiveSp: Float, weight: TextWeight = TextWeight.NORMAL): Float {
    if (text.isEmpty() || effectiveSp <= 0f) return 0f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        // Measuring with textSize = sp gives the width in dp (density cancels out).
        textSize = effectiveSp
        typeface = when (weight) {
            TextWeight.NORMAL -> Typeface.DEFAULT
            TextWeight.MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            TextWeight.BOLD -> Typeface.DEFAULT_BOLD
        }
    }
    return paint.measureText(text)
}

/** Header sizes that depend on the widget density (same values as the layout). */
internal data class HeaderTitleSizes(
    val iconDp: Float,
    val iconGapDp: Float,
    val tempSp: Float,
    val tempGapDp: Float,
    val citySp: Float,
    val conditionSp: Float
)

internal fun headerTitleSizes(veryCompact: Boolean, compactHeight: Boolean): HeaderTitleSizes = when {
    veryCompact -> HeaderTitleSizes(32f, 5f, 22f, 7f, 11f, 10f)
    compactHeight -> HeaderTitleSizes(40f, 8f, 25f, 12f, 14f, 12f)
    else -> HeaderTitleSizes(48f, 8f, 28f, 12f, 16f, 14f)
}

private val CONDITION_SHORT = mapOf(
    "Parcialmente nublado" to "Parc. nublado",
    "Pancadas de chuva" to "Pancadas",
    "Pancadas de neve" to "Panc. de neve",
    "Chuva congelante" to "Chuva cong."
)

private val CITY_PHRASE_SHORT = listOf("Nossa Senhora" to "N. Sra.")

private val CITY_WORD_SHORT = mapOf(
    "Jardim" to "Jd.",
    "São" to "S.",
    "Santa" to "Sta.",
    "Santo" to "Sto.",
    "Senador" to "Sen.",
    "Presidente" to "Pres.",
    "Governador" to "Gov.",
    "Coronel" to "Cel.",
    "Doutor" to "Dr.",
    "Padre" to "Pe."
)

internal fun shortCondition(condition: String): String = CONDITION_SHORT[condition] ?: condition

/** "Jardim do Seridó" → "Jd. do Seridó"; one-word names stay as they are. */
internal fun shortCityName(city: String): String {
    var text = city
    CITY_PHRASE_SHORT.forEach { (long, short) -> text = text.replace(long, short) }
    val words = text.split(' ')
    if (words.size < 2) return city
    return words.joinToString(" ") { CITY_WORD_SHORT[it] ?: it }
}

/**
 * Returns the (city, condition) pair to show on one line. [contentWidthDp] is
 * the width of the whole header row; [reserveRefreshButton] keeps room for ↻
 * when it stays on the title line; [textScale] combines the widget text scale
 * with the system font size. Falls back to the full texts if measuring fails.
 */
internal fun fitHeaderTitle(
    city: String,
    condition: String,
    temperature: String,
    sizes: HeaderTitleSizes,
    contentWidthDp: Float,
    textScale: Float,
    reserveRefreshButton: Boolean
): Pair<String, String> = runCatching {
    val tempWidth = textWidthDp(temperature, sizes.tempSp * textScale, TextWeight.BOLD)
    val refreshWidth = if (reserveRefreshButton) {
        textWidthDp("↻", REFRESH_BUTTON_SP * textScale) + REFRESH_BUTTON_PADDING_DP
    } else 0f
    val available = contentWidthDp - sizes.iconDp - sizes.iconGapDp - tempWidth - sizes.tempGapDp -
        refreshWidth - TITLE_SAFETY_MARGIN_DP
    fun fits(c: String, k: String): Boolean =
        textWidthDp(c, sizes.citySp * textScale, TextWeight.MEDIUM) +
            textWidthDp(" · $k", sizes.conditionSp * textScale) <= available
    val shortCity = shortCityName(city)
    val shortCond = shortCondition(condition)
    listOf(city to condition, city to shortCond, shortCity to condition, shortCity to shortCond)
        .firstOrNull { (c, k) -> fits(c, k) }
        ?: (shortCity to shortCond)
}.getOrDefault(city to condition)

private const val REFRESH_BUTTON_SP = 15f
private const val REFRESH_BUTTON_PADDING_DP = 14f
private const val TITLE_SAFETY_MARGIN_DP = 6f
