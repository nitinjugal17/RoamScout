package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.remote.GoogleMapsIntentHelper
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Pure Google Maps WebView embed supporting Road ("m"), Satellite ("k"), Hybrid ("h"),
 * and Terrain ("p") layers with zero API key, hardened security settings, WebView leak
 * cleanup, and one-tap handoff to the user's signed-in local Google Maps app.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleMapsEmbedView(
    centerLat: Double,
    centerLon: Double,
    queryLabel: String?,
    zoom: Int = 14,
    langCode: String = "en",
    mapTypeParam: String = "m",
    onSwitchToNativeMap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val safeZoom = zoom.coerceIn(4, 20)
    val safeLang = com.example.data.model.AppLanguageCatalog.resolveCode(langCode)
    val safeType = if (mapTypeParam in setOf("m", "k", "h", "p")) mapTypeParam else "m"

    val iframeSrc = remember(centerLat, centerLon, queryLabel, safeZoom, safeLang, safeType) {
        val qParam = if (!queryLabel.isNullOrBlank()) {
            Uri.encode("$queryLabel @ $centerLat,$centerLon")
        } else {
            String.format(Locale.US, "%.6f,%.6f", centerLat, centerLon)
        }
        "https://maps.google.com/maps?q=$qParam&t=$safeType&z=$safeZoom&hl=$safeLang&iwloc=&output=embed"
    }
    val escapedSrc = remember(iframeSrc) {
        iframeSrc.replace("&", "&amp;").replace("\"", "&quot;")
    }
    val htmlDoc = remember(escapedSrc) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=yes">
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #e8ecef; }
            iframe { border: 0; width: 100%; height: 100%; display: block; }
          </style>
        </head>
        <body>
          <iframe src="$escapedSrc" allowfullscreen loading="eager" referrerpolicy="no-referrer-when-downgrade"></iframe>
        </body>
        </html>
        """.trimIndent()
    }
    val loadKey = "$iframeSrc#$reloadNonce"

    LaunchedEffect(loadKey) {
        isLoading = true
        loadError = null
        delay(12_000L)
        if (isLoading) {
            isLoading = false
            loadError = "Google Maps took too long to respond. Retry or open directly in the Google Maps app."
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.parseColor("#E8ECEF"))
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        allowFileAccess = false
                        allowContentAccess = false
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        builtInZoomControls = true
                        displayZoomControls = false
                        setSupportZoom(true)
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            loadError = null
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
                                loadError = error?.description?.toString()
                                    ?: "Unable to reach Google Maps."
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?
                        ) {
                            if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                isLoading = false
                                loadError = "Google Maps returned HTTP ${errorResponse?.statusCode}."
                            }
                        }

                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val target = request?.url ?: return false
                            val scheme = target.scheme?.lowercase(Locale.US).orEmpty()
                            val host = target.host.orEmpty()
                            return if (scheme == "https" && host.contains("google.com") && target.path?.startsWith("/maps") == true) {
                                false
                            } else if (scheme == "https" || scheme == "http" || scheme == "geo") {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, target))
                                }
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
            update = { webView ->
                if (webView.tag != loadKey) {
                    webView.tag = loadKey
                    webView.loadDataWithBaseURL("https://maps.google.com/", htmlDoc, "text/html", "UTF-8", null)
                }
            },
            onRelease = { webView ->
                runCatching {
                    webView.stopLoading()
                    webView.destroy()
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("google_maps_embed_webview")
        )

        if (isLoading && loadError == null) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 4.dp,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Loading Google Maps…", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (loadError != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        "Google Maps Unavailable",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        loadError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                GoogleMapsIntentHelper.openPlaceOrArea(
                                    context = context,
                                    name = queryLabel.orEmpty(),
                                    lat = centerLat,
                                    lon = centerLon
                                )
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open App")
                        }
                        OutlinedButton(onClick = { reloadNonce++ }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}
