package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.model.DistanceUnit
import com.example.data.remote.OverpassNominatimClient
import com.example.data.tour.MasterSuggestion
import com.example.ui.Formatters
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MapLabelMode(val label: String) {
    SMART("Labels"),
    ALL("All Labels"),
    OFF("No Labels")
}

data class RadarPlotItem(
    val id: String,
    val label: String,
    val category: String,
    val subType: String,
    val lat: Double,
    val lon: Double,
    val distanceKm: Double,
    val isToll: Boolean = false,
    val isSaved: Boolean = false,
    val isSuggested: Boolean = false,
    val badgeText: String = "",
    val detailTag: String = ""
)

data class PinCalloutBox(
    val item: RadarPlotItem,
    val pinX: Float,
    val pinY: Float,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

/**
 * Pure-JVM geometry & collision-avoidance helpers for plotting nearby landmarks, dining
 * spots, pit stops, and toll plazas with clear anchored callout popups.
 */
object LiveRadarGeometry {

    fun computeBearingDeg(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): Double {
        val phi1 = Math.toRadians(fromLat)
        val phi2Actual = Math.toRadians(toLat)
        val deltaLon = Math.toRadians(toLon - fromLon)
        val y = sin(deltaLon) * cos(phi2Actual)
        val x = cos(phi1) * sin(phi2Actual) - sin(phi1) * cos(phi2Actual) * cos(deltaLon)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    fun compassLabel(bearingDeg: Double): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val idx = (((bearingDeg % 360.0) + 360.0) % 360.0 + 22.5).toInt() / 45 % 8
        return dirs[idx]
    }

    /**
     * Projects a target coordinate into normalized radar coordinates in [-1f, 1f], where
     * (0, 0) is the user's current position, -Y is North (or forward heading when set),
     * and +X is East (or right of heading).
     */
    fun projectToNormalizedRadar(
        originLat: Double,
        originLon: Double,
        targetLat: Double,
        targetLon: Double,
        maxRadiusKm: Double,
        headingDeg: Float? = null
    ): Pair<Float, Float> {
        val safeMax = maxRadiusKm.coerceAtLeast(0.25)
        val distKm = OverpassNominatimClient.distanceKm(originLat, originLon, targetLat, targetLon)
        val normDist = (distKm / safeMax).coerceIn(0.0, 0.92)
        val absBearing = computeBearingDeg(originLat, originLon, targetLat, targetLon)
        val relBearing = if (headingDeg != null && headingDeg.isFinite()) {
            (absBearing - headingDeg + 360.0) % 360.0
        } else {
            absBearing
        }
        val rad = Math.toRadians(relBearing)
        val nx = (sin(rad) * normDist).toFloat()
        val ny = (-cos(rad) * normDist).toFloat()
        return nx to ny
    }

    fun chooseDisplayRadiusKm(places: List<RadarPlotItem>, fallbackKm: Double): Double {
        val maxNear = places
            .map { it.distanceKm }
            .filter { it.isFinite() && it > 0.05 && it <= 15.0 }
            .sorted()
            .let { sorted ->
                if (sorted.isEmpty()) fallbackKm
                else sorted[(sorted.size * 0.8).toInt().coerceAtMost(sorted.lastIndex)] * 1.15
            }
        return when {
            maxNear <= 0.6 -> 0.75
            maxNear <= 1.2 -> 1.5
            maxNear <= 2.6 -> 3.0
            maxNear <= 4.5 -> 5.0
            maxNear <= 7.5 -> 8.0
            else -> maxNear.coerceAtMost(15.0)
        }
    }

    /**
     * Computes non-overlapping anchored callout popup rectangles for visible pins so every
     * shown label stays crisp and readable across phone, foldable, and tablet screens.
     */
    fun layoutPinCallouts(
        items: List<RadarPlotItem>,
        originLat: Double,
        originLon: Double,
        maxRadiusKm: Double,
        headingDeg: Float?,
        widthPx: Float,
        heightPx: Float,
        selectedId: String?,
        topInsetPx: Float,
        bottomInsetPx: Float,
        sidePadPx: Float,
        calloutWidthPx: Float,
        calloutHeightPx: Float,
        pinGapPx: Float,
        maxLabels: Int
    ): List<PinCalloutBox> {
        if (widthPx <= 0f || heightPx <= 0f || maxLabels <= 0 || items.isEmpty()) return emptyList()
        val cx = widthPx / 2f
        val cy = heightPx / 2f
        val drawR = min(widthPx, heightPx) * 0.42f

        val prioritized = items.sortedWith(
            compareByDescending<RadarPlotItem> { it.id == selectedId }
                .thenByDescending { it.isSuggested }
                .thenByDescending { it.isSaved }
                .thenByDescending { it.isToll }
                .thenBy { it.distanceKm }
        )

        val placed = mutableListOf<PinCalloutBox>()
        val seenLabels = mutableSetOf<String>()
        val centerBoxLeft = cx - calloutWidthPx * 0.25f
        val centerBoxRight = cx + calloutWidthPx * 0.25f
        val centerBoxTop = cy - calloutHeightPx * 0.6f
        val centerBoxBottom = cy + calloutHeightPx * 1.1f

        fun overlapsRect(l1: Float, t1: Float, r1: Float, b1: Float, l2: Float, t2: Float, r2: Float, b2: Float, pad: Float = 4f): Boolean =
            l1 - pad < r2 && r1 + pad > l2 && t1 - pad < b2 && b1 + pad > t2

        for (item in prioritized) {
            if (placed.size >= maxLabels) break
            val isSelected = item.id == selectedId
            val normLabel = item.label.trim().lowercase(Locale.US)
            if (!isSelected && normLabel.isNotEmpty() && !seenLabels.add(normLabel)) {
                continue
            }
            if (isSelected && normLabel.isNotEmpty()) {
                seenLabels.add(normLabel)
            }
            val (nx, ny) = projectToNormalizedRadar(originLat, originLon, item.lat, item.lon, maxRadiusKm, headingDeg)
            val px = cx + nx * drawR
            val py = cy + ny * drawR

            val estW = calloutWidthPx * (if (isSelected) 1.08f else 1.0f)
            val estH = calloutHeightPx

            val candidates = listOf(
                // Above right, above left, right, left, below center
                px + pinGapPx to (py - estH / 2f),
                (px - pinGapPx - estW) to (py - estH / 2f),
                (px - estW / 2f) to (py - pinGapPx - estH),
                (px - estW / 2f) to (py + pinGapPx)
            )

            var chosen: Pair<Float, Float>? = null
            for ((rawL, rawT) in candidates) {
                val l = rawL.coerceIn(sidePadPx, (widthPx - sidePadPx - estW).coerceAtLeast(sidePadPx))
                val t = rawT.coerceIn(topInsetPx, (heightPx - bottomInsetPx - estH).coerceAtLeast(topInsetPx))
                val r = l + estW
                val b = t + estH
                val hitsCenter = !isSelected && overlapsRect(l, t, r, b, centerBoxLeft, centerBoxTop, centerBoxRight, centerBoxBottom, 2f)
                val hitsExisting = placed.any { p -> overlapsRect(l, t, r, b, p.left, p.top, p.left + p.width, p.top + p.height, 4f) }
                if (!hitsCenter && !hitsExisting) {
                    chosen = l to t
                    break
                }
            }

            // Always show the selected pin's popup callout even on dense clusters
            if (chosen == null && isSelected) {
                val fallbackL = (px - estW / 2f).coerceIn(sidePadPx, (widthPx - sidePadPx - estW).coerceAtLeast(sidePadPx))
                val fallbackT = (py - pinGapPx - estH).coerceIn(topInsetPx, (heightPx - bottomInsetPx - estH).coerceAtLeast(topInsetPx))
                chosen = fallbackL to fallbackT
            }

            if (chosen != null) {
                placed.add(PinCalloutBox(item, px, py, chosen.first, chosen.second, estW, estH))
            }
        }
        return placed
    }
}

/**
 * Interactive spatial live map/radar showing:
 * - Animated user location beacon + accuracy pulse + directional heading cone
 * - Live GPS breadcrumb trail & concentric distance rings
 * - Color- and shape-coded pins (tolls as diamonds, saved with gold ring, suggestions highlighted)
 * - Dashed range line from YOU to the selected pin
 * - Tappable popup callout labels anchored directly on visible pins with smart decluttering
 * Works 100% offline with zero API key required.
 */
@Composable
fun LiveNearbyRadarView(
    originLat: Double,
    originLon: Double,
    places: List<PlaceEntity>,
    tolls: List<TollCheckpointEntity>,
    breadcrumbs: List<Pair<Double, Double>>,
    selectedId: String?,
    radiusKm: Double,
    distanceUnit: DistanceUnit,
    headingDeg: Float? = null,
    bottomOverlayPadding: Dp = 0.dp,
    topOverlayPadding: Dp = 0.dp,
    labelMode: MapLabelMode = MapLabelMode.SMART,
    suggestionIds: Set<String> = emptySet(),
    rateMap: Map<String, CurrencyRateEntity> = emptyMap(),
    isLiveGps: Boolean = false,
    showPopupCallouts: Boolean = true,
    onSelectItem: (RadarPlotItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    val pulseTransition = rememberInfiniteTransition(label = "live_radar_pulse")
    val pulseFraction by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_fraction"
    )

    val plotItems = remember(originLat, originLon, places, tolls, suggestionIds, rateMap, distanceUnit) {
        buildList {
            places.take(40).forEach { p ->
                val d = OverpassNominatimClient.distanceKm(originLat, originLon, p.lat, p.lon)
                add(
                    RadarPlotItem(
                        id = p.id,
                        label = p.name,
                        category = p.category,
                        subType = p.subType,
                        lat = p.lat,
                        lon = p.lon,
                        distanceKm = d,
                        isToll = false,
                        isSaved = p.isSaved,
                        isSuggested = p.id in suggestionIds,
                        badgeText = PlaceTypeVisuals.forPlace(p.category, p.subType).label,
                        detailTag = Formatters.distance(d, distanceUnit)
                    )
                )
            }
            tolls.take(16).forEach { t ->
                val d = OverpassNominatimClient.distanceKm(originLat, originLon, t.lat, t.lon)
                val feeStr = ExpenseCatalog.formatMoney(t.feeAmount, t.currencyCode, rateMap)
                add(
                    RadarPlotItem(
                        id = "toll_${t.id}",
                        label = t.name,
                        category = "TOLL",
                        subType = t.tollType,
                        lat = t.lat,
                        lon = t.lon,
                        distanceKm = d,
                        isToll = true,
                        isSuggested = "toll_${t.id}" in suggestionIds,
                        badgeText = "Toll",
                        detailTag = feeStr
                    )
                )
            }
        }
    }

    val effectiveRadiusKm = remember(plotItems, radiusKm) {
        LiveRadarGeometry.chooseDisplayRadiusKm(plotItems, radiusKm.coerceAtLeast(1.0))
    }

    val bgTop = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    val bgBottom = MaterialTheme.colorScheme.surfaceContainerLow
    val ringColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
    val userColor = MaterialTheme.colorScheme.primary
    val trailColor = MaterialTheme.colorScheme.secondary
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val tollPinColor = if (isDark) Color(0xFFF5C96B) else Color(0xFFB45309)
    val savedRingColor = if (isDark) Color(0xFFFFD54F) else Color(0xFFD97706)
    val selectedOutline = MaterialTheme.colorScheme.onSurface
    val calloutBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    val calloutText = MaterialTheme.colorScheme.onSurface
    val calloutSubText = MaterialTheme.colorScheme.onSurfaceVariant
    val pinColors = remember(plotItems, isDark) {
        plotItems.associate { item ->
            item.id to when {
                item.isToll -> tollPinColor
                isDark -> PlaceTypeVisuals.darkSafeAccent(item.category, item.subType)
                else -> PlaceTypeVisuals.forPlace(item.category, item.subType).color
            }
        }
    }

    val hitRadiusPx = with(density) { 28.dp.toPx() }
    val selectedPinPx = with(density) { 9.5.dp.toPx() }
    val normalPinPx = with(density) { 6.2.dp.toPx() }
    val ringThickPx = with(density) { 1.1.dp.toPx() }
    val ringThinPx = with(density) { 0.8.dp.toPx() }
    val axisPx = with(density) { 0.75.dp.toPx() }
    val trailPx = with(density) { 2.4.dp.toPx() }
    val haloPx = with(density) { 14.dp.toPx() }
    val userOuterPx = with(density) { 6.8.dp.toPx() }
    val userInnerPx = with(density) { 4.8.dp.toPx() }
    val strokeOutlinePx = with(density) { 1.6.dp.toPx() }
    val dashLenPx = with(density) { 5.dp.toPx() }

    val calloutWidthDp = 128.dp
    val calloutHeightDp = 32.dp
    val callouts = remember(
        plotItems, originLat, originLon, effectiveRadiusKm, headingDeg, boxSize,
        selectedId, labelMode, showPopupCallouts, topOverlayPadding, bottomOverlayPadding
    ) {
        if (!showPopupCallouts || labelMode == MapLabelMode.OFF || boxSize.width <= 0 || boxSize.height <= 0) {
            emptyList()
        } else {
            val maxLabels = when (labelMode) {
                MapLabelMode.SMART -> if (boxSize.width > with(density) { 500.dp.toPx() }) 10 else 6
                MapLabelMode.ALL -> 24
                MapLabelMode.OFF -> 0
            }
            LiveRadarGeometry.layoutPinCallouts(
                items = plotItems,
                originLat = originLat,
                originLon = originLon,
                maxRadiusKm = effectiveRadiusKm,
                headingDeg = headingDeg,
                widthPx = boxSize.width.toFloat(),
                heightPx = boxSize.height.toFloat(),
                selectedId = selectedId,
                topInsetPx = with(density) { (10.dp + topOverlayPadding).toPx() },
                bottomInsetPx = with(density) { (36.dp + bottomOverlayPadding).toPx() },
                sidePadPx = with(density) { 8.dp.toPx() },
                calloutWidthPx = with(density) { calloutWidthDp.toPx() },
                calloutHeightPx = with(density) { calloutHeightDp.toPx() },
                pinGapPx = with(density) { 12.dp.toPx() },
                maxLabels = maxLabels
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .onSizeChanged { boxSize = it }
            .semantics {
                contentDescription = "Live nearby map showing ${plotItems.size} ${if (plotItems.size == 1) "pin" else "pins"} within ${Formatters.distance(effectiveRadiusKm, distanceUnit)}"
            }
            .pointerInput(plotItems, originLat, originLon, effectiveRadiusKm, headingDeg, boxSize) {
                detectTapGestures { tapOffset ->
                    if (boxSize.width == 0 || boxSize.height == 0) return@detectTapGestures
                    val cx = boxSize.width / 2f
                    val cy = boxSize.height / 2f
                    val drawR = min(boxSize.width, boxSize.height) * 0.42f
                    var bestItem: RadarPlotItem? = null
                    var bestDist = hitRadiusPx
                    plotItems.forEach { item ->
                        val (nx, ny) = LiveRadarGeometry.projectToNormalizedRadar(
                            originLat, originLon, item.lat, item.lon, effectiveRadiusKm, headingDeg
                        )
                        val px = cx + nx * drawR
                        val py = cy + ny * drawR
                        val d = hypot(tapOffset.x - px, tapOffset.y - py)
                        if (d < bestDist) {
                            bestDist = d
                            bestItem = item
                        }
                    }
                    bestItem?.let(onSelectItem)
                }
            }
            .testTag("live_nearby_radar_view")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val drawR = min(size.width, size.height) * 0.42f

            // Ambient radar glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(userColor.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = drawR * 1.15f
                ),
                radius = drawR * 1.15f,
                center = Offset(cx, cy)
            )

            // Concentric distance rings
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(dashLenPx, dashLenPx), 0f)
            listOf(0.33f, 0.66f, 1f).forEachIndexed { idx, frac ->
                drawCircle(
                    color = ringColor,
                    radius = drawR * frac,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = if (idx == 2) ringThickPx else ringThinPx,
                        pathEffect = if (idx == 2) null else dashEffect
                    )
                )
            }

            // Crosshair axes
            drawLine(axisColor, Offset(cx - drawR, cy), Offset(cx + drawR, cy), strokeWidth = axisPx)
            drawLine(axisColor, Offset(cx, cy - drawR), Offset(cx, cy + drawR), strokeWidth = axisPx)

            // Subtle live heading cone pointing forward (upward if heading-up, else along heading)
            if (isLiveGps || headingDeg != null) {
                val coneRadius = drawR * 0.34f
                val conePath = Path().apply {
                    moveTo(cx, cy)
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(
                            cx - coneRadius, cy - coneRadius, cx + coneRadius, cy + coneRadius
                        ),
                        startAngleDegrees = -115f,
                        sweepAngleDegrees = 50f,
                        forceMoveTo = false
                    )
                    close()
                }
                drawPath(
                    path = conePath,
                    brush = Brush.radialGradient(
                        colors = listOf(userColor.copy(alpha = 0.26f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = coneRadius
                    )
                )
            }

            // Animated live GPS accuracy pulse ring
            val pulseRadius = haloPx + (drawR * 0.28f * pulseFraction)
            val pulseAlpha = ((1f - pulseFraction) * (if (isLiveGps) 0.42f else 0.22f)).coerceIn(0f, 1f)
            drawCircle(
                color = userColor.copy(alpha = pulseAlpha),
                radius = pulseRadius,
                center = Offset(cx, cy),
                style = Stroke(width = ringThickPx)
            )

            // Live GPS breadcrumb trail
            if (breadcrumbs.size >= 2) {
                val path = Path()
                breadcrumbs.forEachIndexed { index, (bLat, bLon) ->
                    val (nx, ny) = LiveRadarGeometry.projectToNormalizedRadar(
                        originLat, originLon, bLat, bLon, effectiveRadiusKm, headingDeg
                    )
                    val pt = Offset(cx + nx * drawR, cy + ny * drawR)
                    if (index == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                }
                drawPath(
                    path = path,
                    color = trailColor.copy(alpha = 0.85f),
                    style = Stroke(width = trailPx, cap = StrokeCap.Round)
                )
            }

            // Dashed leader line connecting YOU -> selected pin
            val selectedItem = plotItems.firstOrNull { it.id == selectedId }
            if (selectedItem != null) {
                val (snx, sny) = LiveRadarGeometry.projectToNormalizedRadar(
                    originLat, originLon, selectedItem.lat, selectedItem.lon, effectiveRadiusKm, headingDeg
                )
                val targetPt = Offset(cx + snx * drawR, cy + sny * drawR)
                val selColor = pinColors[selectedItem.id] ?: userColor
                drawLine(
                    color = selColor.copy(alpha = 0.85f),
                    start = Offset(cx, cy),
                    end = targetPt,
                    strokeWidth = trailPx,
                    pathEffect = dashEffect
                )
            }

            // Connector ticks linking each callout box back to its exact pin dot
            callouts.forEach { box ->
                val anchorX = (box.pinX).coerceIn(box.left, box.left + box.width)
                val anchorY = (box.pinY).coerceIn(box.top, box.top + box.height)
                val cColor = pinColors[box.item.id] ?: userColor
                drawLine(
                    color = cColor.copy(alpha = 0.55f),
                    start = Offset(box.pinX, box.pinY),
                    end = Offset(anchorX, anchorY),
                    strokeWidth = ringThickPx
                )
            }

            // Plot nearby place & toll pins
            plotItems.forEach { item ->
                val (nx, ny) = LiveRadarGeometry.projectToNormalizedRadar(
                    originLat, originLon, item.lat, item.lon, effectiveRadiusKm, headingDeg
                )
                val center = Offset(cx + nx * drawR, cy + ny * drawR)
                val isSelected = item.id == selectedId
                val color = pinColors[item.id] ?: userColor
                val r = if (isSelected) selectedPinPx else if (item.isSuggested) normalPinPx * 1.18f else normalPinPx

                if (isSelected) {
                    val selPulse = r * (1.5f + 0.9f * pulseFraction)
                    drawCircle(
                        color = color.copy(alpha = (1f - pulseFraction) * 0.45f),
                        radius = selPulse,
                        center = center
                    )
                    drawCircle(
                        color = selectedOutline,
                        radius = r + strokeOutlinePx,
                        center = center,
                        style = Stroke(width = strokeOutlinePx)
                    )
                } else if (item.isSaved) {
                    drawCircle(
                        color = savedRingColor,
                        radius = r + strokeOutlinePx * 1.35f,
                        center = center,
                        style = Stroke(width = strokeOutlinePx)
                    )
                } else if (item.isSuggested) {
                    drawCircle(
                        color = color.copy(alpha = 0.30f),
                        radius = r * 1.65f,
                        center = center
                    )
                }

                if (item.isToll) {
                    // Distinct diamond marker shape for toll plazas
                    val dPath = Path().apply {
                        moveTo(center.x, center.y - r * 1.25f)
                        lineTo(center.x + r * 1.15f, center.y)
                        lineTo(center.x, center.y + r * 1.25f)
                        lineTo(center.x - r * 1.15f, center.y)
                        close()
                    }
                    drawPath(dPath, color = if (isDark) Color(0xFF0E1D1F) else Color.White, style = Stroke(width = strokeOutlinePx * 1.5f))
                    drawPath(dPath, color = color)
                } else {
                    drawCircle(
                        color = if (isDark) Color(0xFF0E1D1F) else Color.White,
                        radius = r + strokeOutlinePx * 0.7f,
                        center = center
                    )
                    drawCircle(color = color, radius = r, center = center)
                }
            }

            // Center live user beacon
            drawCircle(color = userColor.copy(alpha = 0.24f), radius = haloPx, center = Offset(cx, cy))
            drawCircle(color = Color.White, radius = userOuterPx, center = Offset(cx, cy))
            drawCircle(color = userColor, radius = userInnerPx, center = Offset(cx, cy))
        }

        // Anchored tappable callout popup pills for visible pins
        callouts.forEach { box ->
            val item = box.item
            val isSelected = item.id == selectedId
            val accent = pinColors[item.id] ?: userColor
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = calloutBg,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 0.9.dp,
                    color = if (isSelected) accent else accent.copy(alpha = 0.55f)
                ),
                shadowElevation = if (isSelected) 5.dp else 2.dp,
                modifier = Modifier
                    .offset { IntOffset(box.left.roundToInt(), box.top.roundToInt()) }
                    .size(width = with(density) { box.width.toDp() }, height = with(density) { box.height.toDp() })
                    .clickable { onSelectItem(item) }
                    .testTag("radar_callout_${item.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = calloutText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.badgeText} · ${item.detailTag}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 8.sp,
                                lineHeight = 9.5.sp
                            ),
                            color = calloutSubText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Compass & scale badge
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 8.dp + bottomOverlayPadding)
        ) {
            Text(
                text = if (headingDeg != null) "FWD · ${Formatters.distance(effectiveRadiusKm, distanceUnit)}"
                else "N · ${Formatters.distance(effectiveRadiusKm, distanceUnit)}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        // Pin count legend pill
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 8.dp + bottomOverlayPadding),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "${plotItems.size} ${if (plotItems.size == 1) "pin" else "pins"} · ${callouts.size} labeled",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        // Live center beacon label positioned neatly just below user dot
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isLiveGps) "YOU · LIVE" else "YOU",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Rich, accessible popup card displaying exactly what a selected live map pin or toll is,
 * why it's suggested (when part of Master Suggestions), distance/direction/ETA, and 1-tap actions.
 */
@Composable
fun LiveMapPinPopupCard(
    originLat: Double,
    originLon: Double,
    place: PlaceEntity?,
    toll: TollCheckpointEntity?,
    suggestion: MasterSuggestion?,
    distanceUnit: DistanceUnit,
    rateMap: Map<String, CurrencyRateEntity>,
    onOpenDetails: (String) -> Unit,
    onDirections: (name: String, lat: Double, lon: Double) -> Unit,
    onToggleSave: ((String, Boolean) -> Unit)? = null,
    onOpenTolls: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (place == null && toll == null) return

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(
            1.2.dp,
            if (toll != null) warningContentColor().copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_map_pin_popup_card")
    ) {
        if (toll != null) {
            val d = OverpassNominatimClient.distanceKm(originLat, originLon, toll.lat, toll.lon)
            val compass = LiveRadarGeometry.compassLabel(LiveRadarGeometry.computeBearingDeg(originLat, originLon, toll.lat, toll.lon))
            val feeStr = ExpenseCatalog.formatMoney(toll.feeAmount, toll.currencyCode, rateMap)
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = warningContainerColor(), shape = RoundedCornerShape(8.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Toll, contentDescription = null, tint = warningContentColor(), modifier = Modifier.size(13.dp))
                            Text(
                                "${toll.tollType} · ${if (toll.isEstimated) "Est." else "Exact"} $feeStr",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = warningContentColor()
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close popup", modifier = Modifier.size(18.dp))
                    }
                }
                Text(toll.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${Formatters.distance(d, distanceUnit)} $compass · Auto-add ${if (toll.isAutoTrackEnabled) "ON" else "OFF"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onDirections(toll.name, toll.lat, toll.lon) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                    ) {
                        Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Route")
                    }
                    if (onOpenTolls != null) {
                        OutlinedButton(
                            onClick = onOpenTolls,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 42.dp)
                        ) {
                            Text("Manage Toll")
                        }
                    }
                }
            }
        } else if (place != null) {
            val d = OverpassNominatimClient.distanceKm(originLat, originLon, place.lat, place.lon)
            val compass = LiveRadarGeometry.compassLabel(LiveRadarGeometry.computeBearingDeg(originLat, originLon, place.lat, place.lon))
            val etaMin = ((d / 32.0) * 60.0).roundToInt().coerceAtLeast(1)
            val hasRealRating = place.ratingSignal > 0f && (place.googleRatingCount > 0 || place.reviewCount > 0)
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlacePhotoThumbnail(
                        imageUrl = place.imageUrl,
                        category = place.category,
                        subType = place.subType,
                        contentDescription = place.name,
                        modifier = Modifier.size(50.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PlaceTypeBadge(category = place.category, subType = place.subType, compact = true)
                            if (suggestion != null) {
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(10.dp))
                                        Text(suggestion.badge, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                            }
                        }
                        Text(
                            place.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "${Formatters.distance(d, distanceUnit)} $compass · ~${etaMin}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (place.ratingSignal > 0f) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Icon(
                                        if (hasRealRating) Icons.Rounded.Star else Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = if (hasRealRating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (hasRealRating) String.format(Locale.US, "%.1f", place.ratingSignal)
                                        else String.format(Locale.US, "Info %.1f", place.ratingSignal),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (place.priceLevel.isNotBlank()) {
                                Text(place.priceLevel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close popup", modifier = Modifier.size(18.dp))
                    }
                }

                if (suggestion != null && suggestion.reason.isNotBlank()) {
                    Text(
                        text = "Master pick: ${suggestion.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (place.shortDescription.isNotBlank()) {
                    Text(
                        text = place.shortDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { onOpenDetails(place.id) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 42.dp).testTag("popup_open_details_button")
                    ) {
                        Text("Details", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onDirections(place.name, place.lat, place.lon) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 42.dp).testTag("popup_go_button")
                    ) {
                        Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Go", maxLines = 1)
                    }
                    if (onToggleSave != null) {
                        FilledTonalIconButton(
                            onClick = { onToggleSave(place.id, place.isSaved) },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                if (place.isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (place.isSaved) "Remove bookmark" else "Save bookmark",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
