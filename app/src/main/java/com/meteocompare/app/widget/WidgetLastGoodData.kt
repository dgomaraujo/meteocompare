package com.meteocompare.app.widget

import java.util.concurrent.ConcurrentHashMap

/**
 * Personal build: last successfully loaded widget data, per city and mode,
 * kept for the life of the app process. A new Glance session (every refresh)
 * starts from it instead of the "Loading…" state.
 */
internal object WidgetLastGoodData {
    private val byKey = ConcurrentHashMap<String, WidgetData>()

    private fun key(cityId: String, mode: ForecastMode) = "$cityId|${mode.name}"

    fun get(cityId: String, mode: ForecastMode): WidgetData? = byKey[key(cityId, mode)]

    fun put(cityId: String, mode: ForecastMode, data: WidgetData) {
        if (data.error == null) byKey[key(cityId, mode)] = data
    }
}

/** How long the cache-only pass may take before falling back to the network load. */
internal const val QUICK_CACHE_LOAD_TIMEOUT_MS = 6_000L

/** How long the pre-load before the first frame may take (stored data only). */
internal const val PRELOAD_TIMEOUT_MS = 8_000L

/**
 * Personal build: fills [WidgetLastGoodData] from the forecast stored on the
 * device, before Glance paints the first frame of a new session. Never throws;
 * on timeout or without stored data the widget falls back to the usual load.
 */
internal suspend fun preloadStoredForecast(
    context: android.content.Context,
    appCtx: android.content.Context,
    id: androidx.glance.GlanceId
) {
    runCatching {
        val prefs = androidx.glance.appwidget.state.getAppWidgetState(
            context,
            androidx.glance.state.PreferencesGlanceStateDefinition,
            id
        )
        val cityId = prefs[WidgetPreferences.CityIdKey] ?: return
        val mode = prefs[WidgetPreferences.ForecastModeKey]
            ?.let { runCatching { ForecastMode.valueOf(it).normalized() }.getOrNull() }
            ?: WidgetPreferences.DEFAULT_FORECAST_MODE
        if (WidgetLastGoodData.get(cityId, mode) != null) return
        val stored = kotlinx.coroutines.withTimeoutOrNull(PRELOAD_TIMEOUT_MS) {
            loadWidgetData(appCtx, cityId, mode, cacheOnly = true)
        }
        if (stored != null && stored.error == null) WidgetLastGoodData.put(cityId, mode, stored)
    }
}
