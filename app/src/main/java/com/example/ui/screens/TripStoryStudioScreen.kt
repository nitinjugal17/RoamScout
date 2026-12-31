package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.TourMomentEntity
import com.example.data.local.TourPointEntity
import com.example.data.local.TourSessionEntity
import com.example.data.tour.LocalMediaExporter
import com.example.ui.components.PlaceTypeBadge
import com.example.ui.components.PlaceTypeVisuals
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripStoryStudioScreen(
    session: TourSessionEntity?,
    points: List<TourPointEntity>,
    moments: List<TourMomentEntity>,
    isRenderingMedia: Boolean,
    renderProgress: Float,
    renderStatus: String,
    onBack: () -> Unit,
    onGenerateScript: () -> Unit,
    onSaveScript: (String) -> Unit,
    onExportCollage: () -> Unit,
    onExportVideo: () -> Unit,
    onDeleteMoment: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler { onBack() }

    var scriptDraft by remember(session?.id) { mutableStateOf(session?.storyScript.orEmpty()) }
    var scriptDirty by remember(session?.id) { mutableStateOf(false) }
    var momentPendingDelete by remember { mutableStateOf<TourMomentEntity?>(null) }
    var videoError by remember(session?.videoPath) { mutableStateOf<String?>(null) }
    LaunchedEffect(session?.storyScript) {
        if (session != null && !scriptDirty && session.storyScript.isNotBlank() && scriptDraft != session.storyScript) {
            scriptDraft = session.storyScript
        }
    }

    momentPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { momentPendingDelete = null },
            title = { Text("Delete \"${target.placeName}\"?") },
            text = { Text("This removes the recorded stop from this trip story.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMoment(target.id)
                        momentPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { momentPendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    val collageFile = remember(session?.collagePath) {
        session?.collagePath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
    }
    val videoFile = remember(session?.videoPath) {
        session?.videoPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        session?.title ?: "Trip Story Studio",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("story_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        if (session == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Tour session not found.")
            }
            return@Scaffold
        }

        val dateStr = remember(session.startedAt) {
            SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(session.startedAt))
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Route Summary & Mini Map Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "$dateStr · ${session.startAreaLabel} → ${session.endAreaLabel.ifBlank { session.startAreaLabel }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StoryMetricChip("${String.format(Locale.US, "%.1f", session.totalDistanceKm)} km", "Distance", Modifier.weight(1f))
                            StoryMetricChip("${session.durationMinutes} min", "Duration", Modifier.weight(1f))
                            StoryMetricChip("${moments.size}", "Stops", Modifier.weight(1f))
                        }
                        RoutePolylinePreview(
                            points = points,
                            moments = moments,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                }
            }

            // 2. Render Collage PNG & Local MP4 Video Actions
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Create Collage & Story Video (On-Device)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Renders a 1080×1920 PNG poster and a 720p H.264 MP4 story video locally using Android MediaCodec + MediaMuxer — no cloud upload or API key required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        if (isRenderingMedia || renderStatus.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (isRenderingMedia) {
                                    LinearProgressIndicator(
                                        progress = { renderProgress.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Text(renderStatus, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onExportCollage,
                                enabled = !isRenderingMedia,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("export_collage_button")
                            ) {
                                Icon(Icons.Rounded.Collections, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Collage PNG")
                            }
                            Button(
                                onClick = onExportVideo,
                                enabled = !isRenderingMedia,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("export_video_button")
                            ) {
                                Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Render MP4")
                            }
                        }

                        if (collageFile != null || videoFile != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (collageFile != null) {
                                    OutlinedButton(
                                        onClick = {
                                            val ok = LocalMediaExporter.shareFile(context, collageFile, "image/png", "Share Trip Collage")
                                            if (!ok) android.widget.Toast.makeText(context, "No app available to share PNG", android.widget.Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("share_collage_button")
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share PNG")
                                    }
                                }
                                if (videoFile != null) {
                                    OutlinedButton(
                                        onClick = {
                                            val ok = LocalMediaExporter.shareFile(context, videoFile, "video/mp4", "Share Trip Story Video")
                                            if (!ok) android.widget.Toast.makeText(context, "No app available to share MP4", android.widget.Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("share_video_button")
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share MP4")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3a. Generated Collage Poster Preview
            if (collageFile != null) {
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Trip Collage Preview", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            coil.compose.AsyncImage(
                                model = collageFile,
                                contentDescription = "Rendered trip collage poster",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0E171C))
                            )
                        }
                    }
                }
            }

            // 3b. In-app MP4 Story Video Player Preview
            if (videoFile != null) {
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Story Video Preview", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            if (videoError != null) {
                                Text(
                                    text = videoError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            val controller = MediaController(ctx)
                                            controller.setAnchorView(this)
                                            setMediaController(controller)
                                            tag = videoFile.absolutePath
                                            setVideoURI(Uri.fromFile(videoFile))
                                            setOnPreparedListener { mp ->
                                                mp.isLooping = true
                                                start()
                                            }
                                            setOnErrorListener { _, what, extra ->
                                                videoError = "Could not play video preview ($what/$extra). You can still share the MP4."
                                                true
                                            }
                                        }
                                    },
                                    update = { vv ->
                                        if (vv.tag != videoFile.absolutePath) {
                                            vv.tag = videoFile.absolutePath
                                            vv.setVideoURI(Uri.fromFile(videoFile))
                                        }
                                    },
                                    onRelease = { vv ->
                                        runCatching {
                                            vv.stopPlayback()
                                            vv.setOnPreparedListener(null)
                                            vv.setOnErrorListener(null)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }
                }
            }

            // 4. Story Script Card (MediaPipe LLM / Ollama / Local Narrative)
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Story Narration Script", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                if (session.storyEngine.isNotBlank()) {
                                    Text(
                                        "Engine: ${session.storyEngine}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    scriptDirty = false
                                    onGenerateScript()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("generate_story_script_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Write")
                            }
                        }
                        OutlinedTextField(
                            value = scriptDraft,
                            onValueChange = {
                                scriptDraft = it
                                scriptDirty = it != session.storyScript
                            },
                            label = { Text("Video subtitle narration") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_script_input")
                        )
                        if (scriptDraft != session.storyScript) {
                            OutlinedButton(
                                onClick = {
                                    scriptDirty = false
                                    onSaveScript(scriptDraft)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("save_story_script_button")
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save Script")
                            }
                        }
                    }
                }
            }

            // 5. Moments & Photos Collage Preview
            item {
                Text(
                    "Recorded Stops & Moments (${moments.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            if (moments.isEmpty()) {
                item {
                    Text(
                        "No stops were logged during this tour yet. Start a tour and tap Log on any sight, dining spot, or pit stop to attach notes and photos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(moments, key = { it.id }) { m ->
                    val timeStr = remember(m.visitedAt) {
                        SimpleDateFormat("h:mm a", Locale.US).format(Date(m.visitedAt))
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (m.photoUri.isNotBlank()) {
                                var photoFailed by remember(m.photoUri) { mutableStateOf(false) }
                                if (photoFailed) {
                                    val style = PlaceTypeVisuals.forPlace(m.category, m.subType)
                                    Surface(
                                        color = style.containerColor,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(style.icon, contentDescription = style.label, tint = style.color)
                                        }
                                    }
                                } else {
                                    coil.compose.AsyncImage(
                                        model = Uri.parse(m.photoUri),
                                        contentDescription = m.placeName,
                                        contentScale = ContentScale.Crop,
                                        onError = { photoFailed = true },
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                            } else {
                                val style = PlaceTypeVisuals.forPlace(m.category, m.subType)
                                Surface(
                                    color = style.containerColor,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(style.icon, contentDescription = style.label, tint = style.color)
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                PlaceTypeBadge(category = m.category, subType = m.subType, compact = true)
                                Text(m.placeName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (m.note.isNotBlank()) "$timeStr · ${m.note}" else timeStr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { momentPendingDelete = m },
                                modifier = Modifier.testTag("delete_moment_${m.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete stop")
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun StoryMetricChip(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RoutePolylinePreview(
    points: List<TourPointEntity>,
    moments: List<TourMomentEntity>,
    modifier: Modifier = Modifier
) {
    val bgColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val lineColor = MaterialTheme.colorScheme.primary
    val coords = remember(points, moments) {
        if (points.size >= 2) points.map { it.lat to it.lon } else moments.map { it.lat to it.lon }
    }
    Box(
        modifier = modifier.background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        if (coords.isEmpty()) {
            Text("No GPS trail points recorded", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (coords.size == 1) {
            val m = moments.firstOrNull()
            val style = if (m != null) PlaceTypeVisuals.forPlace(m.category, m.subType) else null
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background((style?.color ?: lineColor).copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(style?.color ?: lineColor)
                        )
                    }
                }
                Text(
                    text = m?.placeName?.let { "$it · 1 stop logged" } ?: "1 GPS point logged",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                val minLat = coords.minOf { it.first }
                val maxLat = coords.maxOf { it.first }
                val minLon = coords.minOf { it.second }
                val maxLon = coords.maxOf { it.second }
                val latSpan = (maxLat - minLat).coerceAtLeast(0.003)
                val lonSpan = (maxLon - minLon).coerceAtLeast(0.003)

                fun tx(lon: Double) = ((lon - minLon) / lonSpan).toFloat() * size.width
                fun ty(lat: Double) = size.height - ((lat - minLat) / latSpan).toFloat() * size.height

                if (coords.size >= 2) {
                    val path = Path()
                    coords.forEachIndexed { idx, (lat, lon) ->
                        val x = tx(lon)
                        val y = ty(lat)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                moments.forEach { m ->
                    val style = PlaceTypeVisuals.forPlace(m.category, m.subType)
                    val pt = Offset(tx(m.lon), ty(m.lat))
                    drawCircle(color = Color.White, radius = 9f, center = pt)
                    drawCircle(color = style.color, radius = 6f, center = pt)
                }
            }
        }
    }
}
