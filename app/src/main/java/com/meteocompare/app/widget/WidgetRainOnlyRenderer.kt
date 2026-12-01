package com.meteocompare.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Personal build: 12-hour strip that shows only the expected rain amount (mm)
 * per hour. Hours without rain stay empty so that any rain stands out.
 */
internal object WidgetRainOnlyRenderer {

    private const val MIN_VISIBLE_MM = 0.05
    private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")
    private const val MIN_SCALE_MM = 2.0

    fun render(
        widthPx: Int,
        heightPx: Int,
        amountsMm: List<Double?>,
        timelineLabels: List<String>,
        textColorArgb: Int,
        density: Float,
        textScale: Float = 1f,
        locale: Locale = Locale.getDefault()
    ): Bitmap {
        require(widthPx > 0) { "widthPx doit être > 0, reçu $widthPx" }
        require(heightPx > 0) { "heightPx doit être > 0, reçu $heightPx" }

        val bitmap = createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val hours = 12
        val values = List(hours) { index ->
            amountsMm.getOrNull(index)?.takeIf { it.isFinite() && it >= 0.0 }
        }
        val rainy = values.map { (it ?: 0.0) >= MIN_VISIBLE_MM }
        val total = values.sumOf { it ?: 0.0 }
        val anyRain = rainy.any { it }

        val lightText = isLight(textColorArgb)
        val barColor = if (lightText) 0xFF64B5F6.toInt() else 0xFF1976D2.toInt()
        val mutedText = withAlpha(textColorArgb, 0.72f)
        val faintLine = withAlpha(textColorArgb, 0.28f)

        // Text sizes in px, shrunk proportionally when the strip is very short.
        val sp = density * textScale.coerceIn(0.85f, 1.4f)
        val pad = 2f * density
        var titleSize = 10f * sp
        var valueSize = 10.5f * sp
        var labelSize = 10f * sp
        val minBarArea = 14f * density
        // Short strip (e.g. when a warning banner is shown): no title row, the
        // bars get that space. The hour axis and per-hour values remain.
        // No title row either when there is no rain: a single centred line says it.
        val compactLayout = heightPx < 72f * density || !anyRain
        val titleBlock = if (compactLayout) 0f else titleSize * 1.3f
        val needed = 2f * pad + titleBlock + valueSize * 1.3f + labelSize * 1.3f + minBarArea + 2f * density
        if (needed > heightPx) {
            val shrink = (heightPx / needed).coerceIn(0.55f, 1f)
            titleSize *= shrink
            valueSize *= shrink
            labelSize *= shrink
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = titleSize
            typeface = Typeface.DEFAULT
        }
        val titleBoldPaint = Paint(titlePaint).apply {
            color = textColorArgb
            typeface = Typeface.DEFAULT_BOLD
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = barColor
            textSize = valueSize
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = labelSize
            typeface = Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = faintLine
            strokeWidth = max(1f, density * 0.8f)
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = barColor }

        // ── Title row (regular height only) ──────────────────────────────
        val chartTop = if (compactLayout) {
            pad
        } else {
            val titleBaseline = pad + titleSize
            canvas.drawText("Precipitação prevista (mm) · próximas 12 h", pad, titleBaseline, titlePaint)
            val totalText = if (anyRain) "acumulado ${formatMm(total, PT_BR)} mm" else "sem precipitação"
            canvas.drawText(
                totalText,
                widthPx - pad - titleBoldPaint.measureText(totalText),
                titleBaseline,
                titleBoldPaint
            )
            titleBaseline + titleSize * 0.45f + 2f * density
        }

        // ── Chart area ───────────────────────────────────────────────────
        val labelBaseline = heightPx - pad - labelSize * 0.25f
        val axisY = labelBaseline - labelSize * 1.15f
        val barTop = chartTop + valueSize * 1.25f
        val maxBarHeight = max(axisY - barTop, 1f)

        val columnWidth = (widthPx - 2f * pad) / hours
        val barWidth = min(columnWidth * 0.56f, 18f * density)
        val corner = min(barWidth / 2f, 3f * density)
        val scaleMm = max(MIN_SCALE_MM, values.maxOf { it ?: 0.0 })

        canvas.drawLine(pad, axisY, widthPx - pad, axisY, linePaint)

        // Hour labels: every hour when they fit, otherwise every other hour.
        val widestLabel = timelineLabels.take(hours).maxOfOrNull { labelPaint.measureText(it) } ?: 0f
        val labelStep = if (widestLabel + 3f * density <= columnWidth) 1 else 2

        for (index in 0 until hours) {
            val centerX = pad + columnWidth * (index + 0.5f)
            val mm = values[index] ?: 0.0
            if (rainy[index]) {
                val barHeight = ((mm / scaleMm) * maxBarHeight).toFloat()
                    .coerceIn(2f * density, maxBarHeight)
                canvas.drawRoundRect(
                    RectF(centerX - barWidth / 2f, axisY - barHeight, centerX + barWidth / 2f, axisY),
                    corner,
                    corner,
                    barPaint
                )
                canvas.drawText(
                    formatMm(mm, PT_BR),
                    centerX,
                    axisY - barHeight - valueSize * 0.3f,
                    valuePaint
                )
            }
            if (index % labelStep == 0) {
                timelineLabels.getOrNull(index)?.let { label ->
                    canvas.drawText(label, centerX, labelBaseline, labelPaint)
                }
            }
        }

        if (!anyRain) {
            val message = "Sem precipitação prevista nas próximas 12 h"
            val messagePaint = Paint(titlePaint).apply {
                textAlign = Paint.Align.CENTER
                textSize = valueSize
            }
            canvas.drawText(message, widthPx / 2f, (chartTop + axisY) / 2f + valueSize * 0.35f, messagePaint)
        }

        return bitmap
    }

    private fun formatMm(value: Double, locale: Locale): String = when {
        value >= 9.95 -> String.format(locale, "%.0f", value)
        else -> String.format(locale, "%.1f", value)
    }

    private fun isLight(argb: Int): Boolean {
        val r = Color.red(argb) / 255.0
        val g = Color.green(argb) / 255.0
        val b = Color.blue(argb) / 255.0
        return 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.5
    }

    private fun withAlpha(argb: Int, alpha: Float): Int {
        val a = (Color.alpha(argb) * alpha).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(argb), Color.green(argb), Color.blue(argb))
    }
}
