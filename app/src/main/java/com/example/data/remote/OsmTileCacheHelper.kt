package com.example.data.remote

import android.content.Context
import java.io.File
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/**
 * Pure Google Maps layer modes supported by Google Maps embeds and the Google Maps app.
 */
enum class MapLayerType(val label: String, val shortLabel: String, val gmapsTypeCode: String) {
    ROAD("Road Map", "Road", "m"),
    SATELLITE("Satellite", "Sat", "k"),
    HYBRID("Hybrid", "Hybrid", "h"),
    TERRAIN("Terrain", "Terrain", "p")
}

data class MapBoundingBox(
    val latNorth: Double,
    val lonEast: Double,
    val latSouth: Double,
    val lonWest: Double
)

/**
 * Lightweight area-bounds helper after migrating exclusively to Google Maps.
 * All third-party tile providers (CARTO, Esri, OpenTopoMap, osmdroid) have been removed.
 */
object OsmTileCacheHelper {

    fun initialize(context: Context, quotaMb: Int = 500) {
        // Ensure legacy osmdroid cache folder is cleaned up if present from older installs
        runCatching {
            val legacyDir = File(context.filesDir, "osmdroid")
            if (legacyDir.exists()) legacyDir.deleteRecursively()
        }
    }

    fun boundingBoxForRadius(centerLat: Double, centerLon: Double, radiusKm: Double): MapBoundingBox {
        val latDelta = radiusKm / 111.0
        val lonDelta = radiusKm / (111.0 * cos(Math.toRadians(centerLat)).coerceAtLeast(0.1))
        return MapBoundingBox(
            latNorth = (centerLat + latDelta).coerceIn(-85.0, 85.0),
            lonEast = (centerLon + lonDelta).coerceIn(-180.0, 180.0),
            latSouth = (centerLat - latDelta).coerceIn(-85.0, 85.0),
            lonWest = (centerLon - lonDelta).coerceIn(-180.0, 180.0)
        )
    }

    fun estimateTileCount(box: MapBoundingBox, minZoom: Int, maxZoom: Int): Int {
        var total = 0
        for (z in minZoom..maxZoom) {
            val n = 2.0.pow(z.toDouble())
            val xMin = ((box.lonWest + 180.0) / 360.0 * n).toInt()
            val xMax = ((box.lonEast + 180.0) / 360.0 * n).toInt()
            val yMin = latToTileY(box.latNorth, n)
            val yMax = latToTileY(box.latSouth, n)
            total += ((xMax - xMin + 1).coerceAtLeast(1) * (yMax - yMin + 1).coerceAtLeast(1))
        }
        return total.coerceAtMost(2000)
    }

    private fun latToTileY(latDeg: Double, n: Double): Int {
        val latRad = Math.toRadians(latDeg.coerceIn(-85.05, 85.05))
        return ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / Math.PI) / 2.0 * n).toInt()
    }

    fun currentTileCacheBytes(): Long = 0L

    fun clearTileCache(context: Context): Boolean {
        return runCatching {
            val legacyDir = File(context.filesDir, "osmdroid")
            if (legacyDir.exists()) legacyDir.deleteRecursively()
            true
        }.getOrDefault(false)
    }

    fun downloadTilesForArea(
        context: Context,
        box: MapBoundingBox,
        minZoom: Int,
        maxZoom: Int,
        onProgress: (done: Int, total: Int) -> Unit,
        onComplete: (errors: Int) -> Unit
    ) {
        // Place data, menus, reviews, and summaries are cached in Room.
        // Interactive map tiles are managed natively in the Google Maps app.
        onProgress(0, 0)
        onComplete(0)
    }
}
