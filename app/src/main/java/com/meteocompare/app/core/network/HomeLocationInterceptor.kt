package com.meteocompare.app.core.network

import okhttp3.Interceptor
import okhttp3.Response
import java.util.Locale
import kotlin.math.abs

/**
 * Personal build: every Open-Meteo request made for the "Natal" favourite is
 * sent with the coordinates of home (Capim Macio) instead of the city centre.
 * The city keeps its name in the app and in the widget.
 *
 * Batched requests carry comma-separated coordinates, so each pair is checked
 * on its own and only the Natal pair is replaced.
 */
internal class HomeLocationInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (!url.host.endsWith("open-meteo.com")) return chain.proceed(request)

        val latitudes = url.queryParameter("latitude")?.split(',') ?: return chain.proceed(request)
        val longitudes = url.queryParameter("longitude")?.split(',') ?: return chain.proceed(request)
        if (latitudes.size != longitudes.size) return chain.proceed(request)

        var changed = false
        val newLatitudes = ArrayList<String>(latitudes.size)
        val newLongitudes = ArrayList<String>(longitudes.size)
        for (index in latitudes.indices) {
            val lat = latitudes[index].trim().toDoubleOrNull()
            val lon = longitudes[index].trim().toDoubleOrNull()
            if (lat != null && lon != null && isNatalCentre(lat, lon)) {
                newLatitudes += format(HOME_LATITUDE)
                newLongitudes += format(HOME_LONGITUDE)
                changed = true
            } else {
                newLatitudes += latitudes[index]
                newLongitudes += longitudes[index]
            }
        }
        if (!changed) return chain.proceed(request)

        val newUrl = url.newBuilder()
            .setEncodedQueryParameter("latitude", newLatitudes.joinToString(","))
            .setEncodedQueryParameter("longitude", newLongitudes.joinToString(","))
            .build()
        return chain.proceed(request.newBuilder().url(newUrl).build())
    }

    private fun isNatalCentre(lat: Double, lon: Double): Boolean =
        abs(lat - NATAL_LATITUDE) <= MATCH_TOLERANCE_DEG && abs(lon - NATAL_LONGITUDE) <= MATCH_TOLERANCE_DEG

    private fun format(value: Double): String = String.format(Locale.US, "%.4f", value)

    private companion object {
        /** Natal as returned by the city search (GeoNames). */
        const val NATAL_LATITUDE = -5.795
        const val NATAL_LONGITUDE = -35.2094
        const val MATCH_TOLERANCE_DEG = 0.05

        /** Home: Capim Macio, Natal/RN. */
        const val HOME_LATITUDE = -5.8560
        const val HOME_LONGITUDE = -35.2000
    }
}
