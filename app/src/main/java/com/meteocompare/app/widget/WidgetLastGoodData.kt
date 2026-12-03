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
