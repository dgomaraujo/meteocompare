package com.meteocompare.app.widget

import android.graphics.Paint
import android.graphics.Typeface

/**
 * Personal build: decides whether "City · condition" and the ↻ button fit on
 * one header line. When they do not (e.g. "Jardim do Seridó · Poucas nuvens"),
 * the condition moves to its own line instead of being cut with "…".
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

/** Line height (dp) of the condition when it gets its own line. */
internal fun conditionLineHeightDp(sizes: HeaderTitleSizes, textScale: Float): Float =
    sizes.conditionSp * textScale * 1.25f

/**
 * True when "City · condition" plus ↻ fit on one line. [contentWidthDp] is the
 * width available to the whole header row; [textScale] combines the widget text
 * scale with the system font size. Falls back to true if measuring fails.
 */
internal fun headerTitleFitsOneLine(
    city: String,
    condition: String,
    temperature: String,
    sizes: HeaderTitleSizes,
    contentWidthDp: Float,
    textScale: Float
): Boolean = runCatching {
    val tempWidth = textWidthDp(temperature, sizes.tempSp * textScale, TextWeight.BOLD)
    val columnWidth = contentWidthDp - sizes.iconDp - sizes.iconGapDp - tempWidth - sizes.tempGapDp
    val refreshWidth = textWidthDp("↻", REFRESH_BUTTON_SP * textScale) + REFRESH_BUTTON_PADDING_DP
    val titleWidth = textWidthDp(city, sizes.citySp * textScale, TextWeight.MEDIUM) +
        textWidthDp(" · $condition", sizes.conditionSp * textScale)
    titleWidth + refreshWidth + TITLE_SAFETY_MARGIN_DP <= columnWidth
}.getOrDefault(true)

private const val REFRESH_BUTTON_SP = 15f
private const val REFRESH_BUTTON_PADDING_DP = 14f
private const val TITLE_SAFETY_MARGIN_DP = 6f
