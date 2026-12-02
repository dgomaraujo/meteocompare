package com.meteocompare.app.widget

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Personal build: INMET severe-weather warnings ("avisos meteorológicos") for
 * one municipality, read from the public INMET feed and filtered by IBGE code.
 */
internal data class InmetWarning(
    val event: String,
    val severity: String,
    val start: LocalDateTime?,
    val end: LocalDateTime?,
    val colorArgb: Int?
) {
    /** 1 = perigo potencial, 2 = perigo, 3 = grande perigo. */
    val severityRank: Int
        get() = when {
            severity.contains("grande", ignoreCase = true) -> 3
            severity.contains("potencial", ignoreCase = true) -> 1
            severity.contains("perigo", ignoreCase = true) -> 2
            else -> 0
        }
}

internal object InmetWarningsSource {
    /** IBGE municipality code of Natal/RN. */
    const val NATAL_GEOCODE = "2408102"

    private const val FEED_URL = "https://apiprevmet3.inmet.gov.br/avisos/ativos"
    private const val CACHE_MS = 60L * 60L * 1000L
    private const val PREFS = "personal_inmet_warnings"
    private const val SEP_FIELD = '\u001F'
    private const val SEP_ITEM = '\u001E'
    private val INMET_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private const val FAILURE_BACKOFF_MS = 20L * 60L * 1000L
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = AtomicBoolean(false)

    /**
     * Warnings already on the device for [geocode], still in force at [now].
     * Never touches the network, so the widget never waits for INMET.
     */
    fun cachedWarnings(context: Context, geocode: String, now: LocalDateTime): List<InmetWarning> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return decode(prefs.getString("warnings_$geocode", null).orEmpty())
            .filter { warning -> warning.end == null || warning.end.isAfter(now) }
    }

    /**
     * Downloads the INMET feed in the background when the copy on the device is
     * older than one hour (20 min pause after a failure). When the warnings for
     * [geocode] change, the widget is redrawn with the new data.
     */
    fun refreshIfStale(context: Context, geocode: String) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nowMs = System.currentTimeMillis()
        if (nowMs - prefs.getLong("fetched_at_$geocode", 0L) < CACHE_MS) return
        if (nowMs - prefs.getLong("failed_at_$geocode", 0L) < FAILURE_BACKOFF_MS) return
        if (!inFlight.compareAndSet(false, true)) return
        backgroundScope.launch {
            try {
                val key = "warnings_$geocode"
                val before = prefs.getString(key, null)
                val fresh = runCatching { encode(fetch(geocode)) }.getOrNull()
                if (fresh != null) {
                    prefs.edit()
                        .putString(key, fresh)
                        .putLong("fetched_at_$geocode", System.currentTimeMillis())
                        .remove("failed_at_$geocode")
                        .apply()
                    if (fresh != before.orEmpty()) WidgetRefreshScheduler.triggerImmediateRefresh(appContext)
                } else {
                    prefs.edit().putLong("failed_at_$geocode", System.currentTimeMillis()).apply()
                }
            } finally {
                inFlight.set(false)
            }
        }
    }

    /** Manual refresh: forget fetch/failure times so the next load asks INMET again. */
    fun invalidate(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith("fetched_at_") || it.startsWith("failed_at_") }
            .forEach { editor.remove(it) }
        editor.apply()
    }

    private fun fetch(geocode: String): List<InmetWarning> {
        val request = Request.Builder().url(FEED_URL).header("Accept", "application/json").build()
        val body = client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "INMET HTTP ${response.code}" }
            response.body?.string().orEmpty()
        }
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val result = mutableListOf<InmetWarning>()
        // "hoje", "futuro"… every top-level array holds warning objects.
        root.values.filterIsInstance<JsonArray>().flatten().forEach { element ->
            val warning = element as? JsonObject ?: return@forEach
            val geocodes = warning.string("geocodes") ?: return@forEach
            if (geocodes.split(',').none { it.trim() == geocode }) return@forEach
            if (warning["encerrado"]?.jsonPrimitive?.booleanOrNull == true) return@forEach
            result += InmetWarning(
                event = warning.string("descricao")?.trim().orEmpty().ifEmpty { "Aviso" },
                severity = warning.string("severidade")?.trim().orEmpty(),
                start = warning.string("inicio")?.let(::parseTime),
                end = warning.string("fim")?.let(::parseTime),
                colorArgb = warning.string("aviso_cor")?.let(::parseColor)
            )
        }
        return result.distinctBy { listOf(it.event, it.severity, it.start, it.end) }
    }

    private fun JsonObject.string(name: String): String? =
        (this[name] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

    private fun parseTime(value: String): LocalDateTime? =
        runCatching { LocalDateTime.parse(value.trim().take(16), INMET_TIME) }.getOrNull()

    private fun parseColor(value: String): Int? = runCatching {
        val hex = value.trim().removePrefix("#")
        if (hex.length != 6) null else (0xFF000000 or hex.toLong(16)).toInt()
    }.getOrNull()

    private fun encode(warnings: List<InmetWarning>): String = warnings.joinToString(SEP_ITEM.toString()) { w ->
        listOf(
            w.event,
            w.severity,
            w.start?.format(INMET_TIME).orEmpty(),
            w.end?.format(INMET_TIME).orEmpty(),
            w.colorArgb?.toString().orEmpty()
        ).joinToString(SEP_FIELD.toString())
    }

    private fun decode(encoded: String): List<InmetWarning> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(SEP_ITEM).mapNotNull { item ->
            val fields = item.split(SEP_FIELD)
            if (fields.size < 5) return@mapNotNull null
            InmetWarning(
                event = fields[0],
                severity = fields[1],
                start = fields[2].takeIf { it.isNotBlank() }?.let(::parseTime),
                end = fields[3].takeIf { it.isNotBlank() }?.let(::parseTime),
                colorArgb = fields[4].toIntOrNull()
            )
        }
    }
}

/**
 * Picks the warning to show: in force now or starting within 24 h, most severe
 * first, then earliest. Returns the banner text and colour.
 */
internal fun inmetBanner(warnings: List<InmetWarning>, now: LocalDateTime): Pair<String, Int?>? {
    val relevant = warnings.filter { w ->
        val startsSoon = w.start == null || !w.start.isAfter(now.plusHours(24))
        val notOver = w.end == null || w.end.isAfter(now)
        startsSoon && notOver
    }
    val chosen = relevant.sortedWith(
        compareByDescending<InmetWarning> { it.severityRank }.thenBy { it.start ?: now }
    ).firstOrNull() ?: return null

    val severity = chosen.severity.lowercase().ifEmpty { "aviso" }
    val event = chosen.event.lowercase().replaceFirstChar { it.uppercase() }
    val active = chosen.start == null || !chosen.start.isAfter(now)
    val time = if (active) {
        chosen.end?.let { "até ${relativeDay(it, now)}${clock(it)}" }
    } else {
        chosen.start?.let { "a partir de ${relativeDay(it, now)}${clock(it)}" }
    }
    val extra = if (relevant.size > 1) " (+${relevant.size - 1})" else ""
    val text = listOfNotNull("⚠ INMET: $event", severity, time).joinToString(" · ") + extra
    return text to chosen.colorArgb
}

private fun clock(time: LocalDateTime): String =
    if (time.minute == 0) "${time.hour}h" else "${time.hour}h${"%02d".format(time.minute)}"

private fun relativeDay(time: LocalDateTime, now: LocalDateTime): String = when (time.toLocalDate()) {
    now.toLocalDate() -> ""
    now.toLocalDate().plusDays(1) -> "amanhã "
    else -> "${time.dayOfMonth}/${time.monthValue} "
}
