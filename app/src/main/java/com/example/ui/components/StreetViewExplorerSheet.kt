package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Streetview
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.PlaceEntity
import com.example.data.remote.GoogleMapsIntentHelper
import kotlinx.coroutines.delay
import java.util.Locale

data class StreetViewTarget(
    val id: String,
    val name: String,
    val category: String,
    val subType: String,
    val lat: Double,
    val lon: Double,
    val distanceKm: Double = 0.0
) {
    companion object {
        fun fromPlace(place: PlaceEntity) = StreetViewTarget(
            id = place.id,
            name = place.name,
            category = place.category,
            subType = place.subType,
            lat = place.lat,
            lon = place.lon,
            distanceKm = place.distanceKm
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StreetViewExplorerSheet(
    initialTarget: StreetViewTarget,
    upcomingTargets: List<StreetViewTarget>,
    isOffline: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val allTargets = remember(initialTarget, upcomingTargets) {
        buildList {
            add(initialTarget)
            upcomingTargets.filter { it.id != initialTarget.id }.forEach { add(it) }
        }
    }

    var currentIndex by remember(initialTarget.id) { mutableIntStateOf(0) }
    val active = allTargets.getOrElse(currentIndex) { initialTarget }

    var headingDeg by remember(active.id) { mutableIntStateOf(0) }
    var useAerialMode by remember(isOffline) { mutableStateOf(isOffline) }
    var isLoading by remember(active.id) { mutableStateOf(!isOffline) }
    var panoError by remember(active.id) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(active.id) { mutableIntStateOf(0) }

    val panoSrc = remember(active.lat, active.lon, headingDeg) {
        String.format(
            Locale.US,
            "https://maps.google.com/maps?q=&layer=c&cbll=%.6f,%.6f&cbp=11,%d,0,0,0&output=svembed",
            active.lat,
            active.lon,
            headingDeg
        )
    }
    val htmlDoc = remember(panoSrc) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #102026; }
            iframe { border: 0; width: 100%; height: 100%; display: block; }
          </style>
        </head>
        <body>
          <iframe src="$panoSrc" allowfullscreen loading="eager" referrerpolicy="no-referrer-when-downgrade"></iframe>
        </body>
        </html>
        """.trimIndent()
    }
    val loadKey = "$panoSrc#$reloadNonce"

    LaunchedEffect(loadKey, useAerialMode) {
        if (useAerialMode) {
            isLoading = false
            panoError = null
            return@LaunchedEffect
        }
        isLoading = true
        panoError = null
        delay(9_000L)
        if (isLoading) {
            isLoading = false
            panoError = "Street View panorama timed out here. Switch to Aerial Z18 Detail or open Google Street View directly."
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaceTypeBadge(category = active.category, subType = active.subType, compact = true)
                        if (active.distanceKm > 0.0) {
                            Text(
                                String.format(Locale.US, "%.1f km ahead", active.distanceKm),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        active.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        String.format(Locale.US, "%.5f, %.5f · Heading %d°", active.lat, active.lon, headingDeg),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("street_view_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Street View")
                }
            }

            // Mode switcher: Live Street View vs Aerial Z18 Detail
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = !useAerialMode && !isOffline,
                    enabled = !isOffline,
                    onClick = {
                        useAerialMode = false
                        reloadNonce++
                    },
                    label = { Text("Live Street View") },
                    leadingIcon = { Icon(Icons.Rounded.Streetview, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sv_mode_pano_chip")
                )
                FilterChip(
                    selected = useAerialMode || isOffline,
                    onClick = { useAerialMode = true },
                    label = { Text(if (isOffline) "Offline Aerial" else "Aerial Z18 Detail") },
                    leadingIcon = { Icon(Icons.Rounded.SatelliteAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sv_mode_aerial_chip")
                )
            }

            // Viewport: Live Street View Panorama or High-Res Aerial Z18 Satellite Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF102026))
            ) {
                if (useAerialMode || isOffline) {
                    AerialDetailPreview(
                        lat = active.lat,
                        lon = active.lon,
                        label = active.name,
                        isOffline = isOffline,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(android.graphics.Color.parseColor("#102026"))
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    loadsImagesAutomatically = true
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        panoError = null
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isLoading = false
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            isLoading = false
                                            panoError = error?.description?.toString() ?: "Street View unavailable."
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?
                                    ) {
                                        if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                            isLoading = false
                                            panoError = "Street View HTTP ${errorResponse?.statusCode}."
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val target = request?.url ?: return false
                                        val scheme = target.scheme?.lowercase(Locale.US).orEmpty()
                                        val host = target.host.orEmpty()
                                        return if (scheme == "https" && host.contains("google.com")) {
                                            false
                                        } else if (scheme == "https" || scheme == "http" || scheme == "geo") {
                                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, target)) }
                                            true
                                        } else {
                                            true
                                        }
                                    }
                                }
                                tag = loadKey
                                loadDataWithBaseURL("https://maps.google.com/", htmlDoc, "text/html", "UTF-8", null)
                            }
                        },
                        update = { wv ->
                            if (wv.tag != loadKey) {
                                wv.tag = loadKey
                                wv.loadDataWithBaseURL("https://maps.google.com/", htmlDoc, "text/html", "UTF-8", null)
                            }
                        },
                        onRelease = { wv ->
                            runCatching {
                                wv.stopLoading()
                                wv.destroy()
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("street_view_webview")
                    )

                    if (isLoading && panoError == null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Loading Street View…", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (panoError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Text(
                                    panoError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { useAerialMode = true }) {
                                        Text("Aerial Z18")
                                    }
                                    OutlinedButton(onClick = { reloadNonce++ }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Retry")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 360° Compass Heading Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = { headingDeg = (headingDeg - 45 + 360) % 360 },
                    modifier = Modifier.testTag("sv_rotate_left")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.RotateLeft, contentDescription = "Rotate left 45 degrees")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("N" to 0, "E" to 90, "S" to 180, "W" to 270).forEach { (lbl, deg) ->
                        FilterChip(
                            selected = headingDeg == deg,
                            onClick = { headingDeg = deg },
                            label = { Text(lbl) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                FilledTonalIconButton(
                    onClick = { headingDeg = (headingDeg + 45) % 360 },
                    modifier = Modifier.testTag("sv_rotate_right")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate right 45 degrees")
                }
            }

            // Future Area / Upcoming Stops Switcher
            if (allTargets.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Upcoming / Future Areas (${currentIndex + 1}/${allTargets.size})",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { currentIndex = (currentIndex - 1).coerceAtLeast(0) },
                                enabled = currentIndex > 0,
                                modifier = Modifier.testTag("sv_prev_stop")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous stop")
                            }
                            IconButton(
                                onClick = { currentIndex = (currentIndex + 1).coerceAtMost(allTargets.lastIndex) },
                                enabled = currentIndex < allTargets.lastIndex,
                                modifier = Modifier.testTag("sv_next_stop")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next upcoming stop")
                            }
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 4.dp)
                    ) {
                        itemsIndexed(allTargets.take(12), key = { _, item -> item.id }) { idx, stop ->
                            val selected = idx == currentIndex
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .width(175.dp)
                                    .clickable { currentIndex = idx }
                                    .testTag("sv_upcoming_chip_${stop.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    PlaceTypeBadge(category = stop.category, subType = stop.subType, compact = true)
                                    Text(
                                        stop.name,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (stop.distanceKm <= 0.05) "Current focus"
                                        else String.format(Locale.US, "%.1f km ahead", stop.distanceKm),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary Launch Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        GoogleMapsIntentHelper.openStreetView(context, active.lat, active.lon, headingDeg)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sv_open_gmaps_pano_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Full Street View")
                }
                FilledTonalButton(
                    onClick = {
                        GoogleMapsIntentHelper.openDirections(context, active.name, active.lat, active.lon)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sv_directions_button")
                ) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Go")
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AerialDetailPreview(
    lat: Double,
    lon: Double,
    label: String,
    isOffline: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(modifier = modifier) {
        if (isOffline) {
            Surface(
                color = Color(0xFF102026),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = Color(0xFF7BE3D9),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Offline — Google Maps Satellite needs internet or your offline maps inside the Google Maps app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            GoogleMapsIntentHelper.openPlaceOrArea(context, label, "", lat, lon)
                        }
                    ) {
                        Text("Open Google Maps App")
                    }
                }
            }
        } else {
            GoogleMapsEmbedView(
                centerLat = lat,
                centerLon = lon,
                queryLabel = label,
                zoom = 18,
                mapTypeParam = "k",
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("sv_aerial_map_view")
            )
        }
        Surface(
            color = Color(0xCC0D1B22),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                if (isOffline) "OFFLINE · NO LIVE AERIAL" else "GOOGLE SATELLITE · Z18",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFF7BE3D9),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
