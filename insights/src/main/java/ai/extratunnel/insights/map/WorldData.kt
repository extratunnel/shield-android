// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.map

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Natural Earth 1:110m countries (public domain), simplified to a dot grid plus outlines and stored in
 * assets/world110m.txt. Coordinates are plain equirectangular, cropped to latitudes [LAT_BOT, LAT_TOP].
 */
@Immutable
class Country(
    val iso: String,
    val name: String,
    val labelLon: Float,
    val labelLat: Float,
    /** Dot grid cells, as interleaved col,row pairs. */
    val dots: IntArray,
    /** Simplified outer rings, as interleaved lon,lat pairs. */
    val rings: List<FloatArray>,
)

@Immutable
class WorldData(val countries: List<Country>, val step: Float, val latTop: Float, val latBot: Float, val cols: Int, val rows: Int) {
    val byIso: Map<String, Country> = countries.associateBy { it.iso }

    /** Map width : height. */
    val aspect: Float get() = 360f / (latTop - latBot)

    /** Project lon/lat to a w x h box. */
    fun project(lon: Float, lat: Float, w: Float, h: Float) = Offset((lon + 180f) / 360f * w, (latTop - lat) / (latTop - latBot) * h)

    fun dotLonLat(col: Int, row: Int): Pair<Float, Float> = (-180f + step / 2 + col * step) to (latTop - row * step)

    companion object {
        @Volatile private var cached: WorldData? = null

        fun load(context: Context): WorldData = cached ?: synchronized(this) {
            cached ?: parse(context.assets.open("world110m.txt").bufferedReader().readText()).also { cached = it }
        }

        fun parse(text: String): WorldData {
            var step = 2f; var top = 84f; var bot = -58f; var cols = 180; var rows = 72
            val list = ArrayList<Country>(180)
            text.lineSequence().forEach { line ->
                if (line.isBlank()) return@forEach
                if (line.startsWith("#")) {
                    if (line.contains("step=")) line.removePrefix("#").trim().split(' ').forEach { kv ->
                        val (k, v) = kv.split('=').let { it[0] to it.getOrNull(1) }
                        when (k) { "step" -> step = v!!.toFloat(); "latTop" -> top = v!!.toFloat(); "latBot" -> bot = v!!.toFloat(); "cols" -> cols = v!!.toInt(); "rows" -> rows = v!!.toInt() }
                    }
                    return@forEach
                }
                val parts = line.split('|')
                if (parts.size < 5) return@forEach
                val (lx, ly) = parts[2].split(',').map { it.toFloat() / 10f }
                val dotsTxt = parts[3].trim()
                val dots = if (dotsTxt.isEmpty()) IntArray(0) else dotsTxt.split(' ').flatMap { it.split(',') }.map { it.toInt() }.toIntArray()
                val rings = parts[4].split(';').filter { it.isNotBlank() }.map { r ->
                    r.trim().split(' ').flatMap { it.split(',') }.map { it.toFloat() / 10f }.toFloatArray()
                }
                list += Country(parts[0], parts[1], lx, ly, dots, rings)
            }
            return WorldData(list, step, top, bot, cols, rows)
        }

        /** Rough centroids for places too small for the 110m map. */
        val extraPoints: Map<String, Pair<Float, Float>> = mapOf("SG" to (103.8f to 1.35f), "HK" to (114.2f to 22.3f), "MT" to (14.4f to 35.9f), "BH" to (50.6f to 26.1f))
    }
}

@Composable
fun rememberWorldData(): WorldData? {
    val ctx = LocalContext.current.applicationContext
    return produceState<WorldData?>(null) { value = withContext(Dispatchers.Default) { WorldData.load(ctx) } }.value
}
