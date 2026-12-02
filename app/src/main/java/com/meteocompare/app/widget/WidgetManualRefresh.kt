package com.meteocompare.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Personal build: "↻" on the widget downloads the forecast right away,
 * whatever the refresh interval, and re-checks the INMET warnings.
 */
internal object ManualRefreshFlag {
    private const val PREFS = "personal_manual_refresh"
    private const val KEY = "requested_at"
    private const val WINDOW_MS = 2L * 60L * 1000L

    fun request(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY, System.currentTimeMillis()).commit()
    }

    fun isPending(context: Context): Boolean {
        val requestedAt = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY, 0L)
        return System.currentTimeMillis() - requestedAt in 0..WINDOW_MS
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }
}

class WidgetManualRefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        ManualRefreshFlag.request(context)
        InmetWarningsSource.invalidate(context)
        WidgetRefreshScheduler.triggerImmediateRefresh(context)
    }
}

@Composable
internal fun WidgetManualRefreshButton(color: ColorProvider) {
    Text(
        text = "↻",
        style = TextStyle(color = color, fontSize = (15.sp).widgetScaled()),
        modifier = GlanceModifier
            .clickable(actionRunCallback<WidgetManualRefreshAction>())
            .padding(start = 12.dp, end = 2.dp, top = 0.dp, bottom = 0.dp),
        maxLines = 1
    )
}

/**
 * Personal build: "↻ 19h40" at the end of the wind line — the time the
 * forecast was last downloaded; tapping it refreshes now.
 */
@Composable
internal fun WidgetRefreshWithTime(
    updatedLabel: String?,
    iconColor: ColorProvider,
    textColor: ColorProvider,
    fontSizeSp: Float
) {
    Row(
        modifier = GlanceModifier
            .clickable(actionRunCallback<WidgetManualRefreshAction>())
            .padding(start = 2.dp, end = 6.dp, top = 0.dp, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "↻",
            style = TextStyle(color = iconColor, fontSize = ((fontSizeSp + 2f).sp).widgetScaled()),
            maxLines = 1
        )
        if (!updatedLabel.isNullOrBlank()) {
            Text(
                text = " $updatedLabel",
                style = TextStyle(color = textColor, fontSize = (fontSizeSp.sp).widgetScaled()),
                maxLines = 1
            )
        }
    }
}
