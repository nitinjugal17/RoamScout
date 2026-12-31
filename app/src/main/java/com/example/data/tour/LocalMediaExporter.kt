package com.example.data.tour

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.local.TourMomentEntity
import com.example.data.local.TourPointEntity
import com.example.data.local.TourSessionEntity
import com.example.ui.components.PlaceTypeVisuals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LocalMediaExporter {

    private fun storiesDir(context: Context): File =
        File(context.cacheDir, "stories").apply {
            mkdirs()
            val cutoff = System.currentTimeMillis() - 7L * 86_400_000L
            listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach {
                runCatching { it.delete() }
            }
        }

    private fun categoryColorInt(category: String): Int = when (category.uppercase(Locale.US)) {
        "TOURIST" -> 0xFF006D77.toInt()
        "FOOD" -> 0xFFC2640A.toInt()
        "WASHROOM" -> 0xFF3949AB.toInt()
        "FUEL" -> 0xFFC62828.toInt()
        "REST_AREA" -> 0xFF2E7D32.toInt()
        "SHOPPING" -> 0xFF6A1B9A.toInt()
        "MEDICAL" -> 0xFFD84315.toInt()
        "PARKING" -> 0xFF455A64.toInt()
        else -> 0xFF006D77.toInt()
    }

    private fun decodeSampledBitmap(context: Context, uriStr: String, reqW: Int, reqH: Int): Bitmap? {
        if (uriStr.isBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriStr)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > reqW * 2 || bounds.outHeight / sample > reqH * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            // Respect EXIF orientation so camera photos appear upright in collages & MP4 videos
            val orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { exIn ->
                    android.media.ExifInterface(exIn).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: android.media.ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)

            val matrix = android.graphics.Matrix()
            when (orientation) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                else -> return decoded
            }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        }.getOrNull()
    }

    suspend fun renderTripCollagePng(
        context: Context,
        session: TourSessionEntity,
        points: List<TourPointEntity>,
        moments: List<TourMomentEntity>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val width = 1080
            val height = 1920
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val outFile = File(storiesDir(context), "roam_collage_${session.id}_${System.currentTimeMillis()}.png")
            try {
                val canvas = Canvas(bitmap)

            // Background
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(0xFF0F1F24.toInt(), 0xFF153238.toInt(), 0xFF0E171C.toInt()),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            // Accent header banner
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }
            canvas.drawRoundRect(RectF(48f, 52f, width - 48f, 290f), 34f, 34f, cardPaint)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF7BE3D9.toInt()
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("ROAM SCOUT · TRIP STORY COLLAGE", 88f, 108f, labelPaint)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 54f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            drawWrappedText(canvas, session.title.ifBlank { "Road Trip Story" }, 88f, 130f, width - 176, titlePaint, 2)

            val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(session.startedAt))
            val stopWord = if (moments.size == 1) "stop" else "stops"
            val stats = "$dateStr  ·  ${String.format(Locale.US, "%.1f", session.totalDistanceKm)} km  ·  ${session.durationMinutes} min  ·  ${moments.size} $stopWord"
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFD6E6E8.toInt()
                textSize = 28f
            }
            canvas.drawText(stats, 88f, 260f, metaPaint)

            // Route Map Card
            val mapRect = RectF(48f, 320f, width - 48f, 670f)
            drawRouteCard(canvas, mapRect, points, moments)

            // Dynamic Collage Grid (up to 6 moments)
            val displayMoments = moments.take(6)
            val gridTop = 708f
            val gridBottom = 1520f
            val gap = 20f
            val cols = 2
            val rows = if (displayMoments.size <= 2) 1 else if (displayMoments.size <= 4) 2 else 3
            val cellW = (width - 96f - gap) / cols
            val cellH = (gridBottom - gridTop - gap * (rows - 1)) / rows

            if (displayMoments.isEmpty()) {
                val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1FFFFFFF }
                val rect = RectF(48f, gridTop, width - 48f, gridTop + 340f)
                canvas.drawRoundRect(rect, 28f, 28f, emptyPaint)
                val emptyText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFCFD8DC.toInt()
                    textSize = 34f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("Route recorded cleanly across ${session.startAreaLabel}", width / 2f, gridTop + 150f, emptyText)
                canvas.drawText("Log stops with photos in Tour Mode to fill the collage grid", width / 2f, gridTop + 210f, emptyText)
            } else {
                displayMoments.forEachIndexed { idx, moment ->
                    val r = idx / cols
                    val c = idx % cols
                    val left = 48f + c * (cellW + gap)
                    val top = gridTop + r * (cellH + gap)
                    drawMomentTile(context, canvas, RectF(left, top, left + cellW, top + cellH), moment)
                }
            }

            // Story Caption Footer
            val footerRect = RectF(48f, 1560f, width - 48f, 1850f)
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF17363C.toInt() }
            canvas.drawRoundRect(footerRect, 30f, 30f, footerPaint)
            val captionHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF7BE3D9.toInt()
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val engineLabel = session.storyEngine.ifBlank { "LOCAL STORY" }.uppercase(Locale.US)
            canvas.drawText("NARRATION · $engineLabel", 84f, 1608f, captionHeader)

            val scriptText = session.storyScript.ifBlank {
                "Explored ${session.startAreaLabel} covering ${String.format(Locale.US, "%.1f", session.totalDistanceKm)} km with ${moments.size} saved memories."
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 27f
            }
            drawWrappedText(canvas, scriptText, 84f, 1628f, width - 168, bodyPaint, 6)

            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            } finally {
                bitmap.recycle()
            }

            saveToMediaStoreImage(context, outFile, "RoamScout_${session.id}_Collage.png")
            outFile
        }.onFailure {
            runCatching {
                storiesDir(context).listFiles()
                    ?.filter { it.name.startsWith("roam_collage_${session.id}_") && it.length() < 1024L }
                    ?.forEach { f -> f.delete() }
            }
        }
    }

    suspend fun renderTripVideoMp4(
        context: Context,
        session: TourSessionEntity,
        points: List<TourPointEntity>,
        moments: List<TourMomentEntity>,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val width = 1280
            val height = 720
            val fps = 24
            val frameUs = 1_000_000L / fps
            val outFile = File(storiesDir(context), "roam_story_${session.id}_${System.currentTimeMillis()}.mp4")

            // Prepare scenes: Intro + Route Draw + Up to 6 Moments + Outro
            val introFrames = fps * 2
            val routeFrames = fps * 3
            val selectedMoments = moments.take(6)
            val momentFramesEach = fps * 2 + fps / 2 // 2.5s each
            val outroFrames = fps * 2
            val totalFrames = introFrames + routeFrames + (selectedMoments.size * momentFramesEach) + outroFrames

            val momentBitmaps = selectedMoments.map { m ->
                decodeSampledBitmap(context, m.photoUri, 640, 480)
            }

            val sentences = session.storyScript
                .split(Regex("(?<=[.!?])\\s+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_800_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            var codec: MediaCodec? = null
            var muxer: MediaMuxer? = null
            var surface: android.view.Surface? = null
            var muxerStarted = false
            var trackIndex = -1
            var lastMuxedPts = -1L

            try {
                codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                surface = codec.createInputSurface()
                codec.start()

                muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val bufferInfo = MediaCodec.BufferInfo()
                var frameIndex = 0

                fun drain(endOfStream: Boolean) {
                    if (endOfStream) codec.signalEndOfInputStream()
                    var eosWaits = 0
                    while (true) {
                        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                        when {
                            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                if (!endOfStream) break
                                eosWaits++
                                if (eosWaits > 150) break // Prevent infinite hang on buggy encoders
                            }
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                if (!muxerStarted) {
                                    trackIndex = muxer.addTrack(codec.outputFormat)
                                    muxer.start()
                                    muxerStarted = true
                                }
                            }
                            outIdx >= 0 -> {
                                val data = codec.getOutputBuffer(outIdx)
                                if (data != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                                    val syntheticPts = (lastMuxedPts + frameUs).coerceAtLeast(0L)
                                    val outInfo = MediaCodec.BufferInfo().apply {
                                        offset = bufferInfo.offset
                                        size = bufferInfo.size
                                        presentationTimeUs = if (lastMuxedPts < 0L) 0L else syntheticPts
                                        flags = bufferInfo.flags
                                    }
                                    lastMuxedPts = outInfo.presentationTimeUs
                                    data.position(outInfo.offset)
                                    data.limit(outInfo.offset + outInfo.size)
                                    muxer.writeSampleData(trackIndex, data, outInfo)
                                }
                                codec.releaseOutputBuffer(outIdx, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                            }
                        }
                    }
                }

                fun renderFrame(statusMsg: String, drawBlock: (Canvas) -> Unit) {
                    val canvas = surface.lockCanvas(null)
                    try {
                        drawBlock(canvas)
                    } finally {
                        surface.unlockCanvasAndPost(canvas)
                    }
                    drain(endOfStream = false)
                    frameIndex++
                    if (frameIndex % 6 == 0 || frameIndex == totalFrames) {
                        onProgress((frameIndex.toFloat() / totalFrames.coerceAtLeast(1)).coerceIn(0f, 1f), statusMsg)
                    }
                }

                // 1. Intro Scene
                for (i in 0 until introFrames) {
                    coroutineContext.ensureActive()
                    val t = i.toFloat() / introFrames.coerceAtLeast(1)
                    renderFrame("Rendering title intro...") { c ->
                        drawVideoBackground(c, width, height, 0xFF0A1D24.toInt(), 0xFF154247.toInt())
                        val alpha = (t * 2.2f).coerceIn(0f, 1f)
                        val pLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb((alpha * 255).toInt(), 123, 227, 217)
                            textSize = 26f
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        }
                        c.drawText("ROAM SCOUT · TRIP STORY", width / 2f, 220f, pLabel)
                        val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb((alpha * 255).toInt(), 255, 255, 255)
                            textSize = 68f
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        }
                        c.drawText(session.title.ifBlank { "My Road Trip" }.take(28), width / 2f, 340f, pTitle)
                        val sub = "${session.startAreaLabel} → ${session.endAreaLabel.ifBlank { session.startAreaLabel }}  ·  ${String.format(Locale.US, "%.1f", session.totalDistanceKm)} km"
                        val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb((alpha * 230).toInt(), 214, 232, 234)
                            textSize = 30f
                            textAlign = Paint.Align.CENTER
                        }
                        c.drawText(sub, width / 2f, 420f, pSub)
                        drawSubtitleBar(c, width, height, sentences.firstOrNull().orEmpty())
                    }
                }

                // 2. Animated Route Scene
                for (i in 0 until routeFrames) {
                    coroutineContext.ensureActive()
                    val t = i.toFloat() / (routeFrames - 1).coerceAtLeast(1)
                    renderFrame("Animating route map...") { c ->
                        drawVideoBackground(c, width, height, 0xFF0E2329.toInt(), 0xFF1A3A40.toInt())
                        val head = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = 0xFF7BE3D9.toInt()
                            textSize = 30f
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        }
                        c.drawText("ROUTE REPLAY · ${String.format(Locale.US, "%.1f", session.totalDistanceKm)} KM · ${session.durationMinutes} MIN", 72f, 84f, head)
                        drawRouteCard(c, RectF(72f, 118f, width - 72f, height - 150f), points, moments, progress = t)
                        drawSubtitleBar(c, width, height, sentences.getOrElse(1) { "Every stop and road-trip pit stop captured offline." })
                    }
                }

                // 3. Moment Highlight Cards
                selectedMoments.forEachIndexed { idx, moment ->
                    val bmp = momentBitmaps.getOrNull(idx)
                    val subtitle = if (moment.note.isNotBlank()) moment.note else moment.subType.ifBlank { "Recorded stop along your route" }
                    for (f in 0 until momentFramesEach) {
                        coroutineContext.ensureActive()
                        val t = f.toFloat() / momentFramesEach.coerceAtLeast(1)
                        renderFrame("Rendering stop ${idx + 1}/${selectedMoments.size}...") { c ->
                            drawVideoBackground(c, width, height, 0xFF112028.toInt(), 0xFF1F3840.toInt())
                            val badgeColor = categoryColorInt(moment.category)
                            val badgeRect = RectF(72f, 64f, 340f, 118f)
                            val bPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeColor }
                            c.drawRoundRect(badgeRect, 18f, 18f, bPaint)
                            val bText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.WHITE
                                textSize = 24f
                                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                            }
                            c.drawText(PlaceTypeVisuals.forPlace(moment.category, moment.subType).label.uppercase(Locale.US), 96f, 100f, bText)

                            val counter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = 0xFFCFD8DC.toInt()
                                textSize = 24f
                                textAlign = Paint.Align.RIGHT
                            }
                            c.drawText("STOP ${idx + 1} / ${selectedMoments.size}", width - 72f, 100f, counter)

                            if (bmp != null) {
                                val photoRect = RectF(72f, 150f, 640f, 540f)
                                drawCenterCropBitmap(c, bmp, photoRect, zoom = 1.0f + t * 0.08f)
                                val titleP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.WHITE
                                    textSize = 48f
                                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                                }
                                drawWrappedText(c, moment.placeName, 690f, 200f, 520, titleP, 3)
                                val timeStr = SimpleDateFormat("h:mm a", Locale.US).format(Date(moment.visitedAt))
                                val metaP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = 0xFF7BE3D9.toInt()
                                    textSize = 26f
                                }
                                c.drawText("${moment.subType.ifBlank { moment.category }} · $timeStr", 690f, 380f, metaP)
                            } else {
                                val cardRect = RectF(72f, 160f, width - 72f, 520f)
                                val cardP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }
                                c.drawRoundRect(cardRect, 28f, 28f, cardP)
                                val accentBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeColor }
                                c.drawRoundRect(RectF(72f, 160f, 98f, 520f), 12f, 12f, accentBar)
                                val titleP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.WHITE
                                    textSize = 56f
                                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                                }
                                drawWrappedText(c, moment.placeName, 140f, 240f, width - 260, titleP, 2)
                                val timeStr = SimpleDateFormat("h:mm a", Locale.US).format(Date(moment.visitedAt))
                                val metaP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = 0xFFD6E8EA.toInt()
                                    textSize = 30f
                                }
                                c.drawText("${moment.subType.ifBlank { moment.category }}  ·  Visited at $timeStr", 140f, 430f, metaP)
                            }
                            drawSubtitleBar(c, width, height, subtitle)
                        }
                    }
                }

                // 4. Outro Scene
                for (i in 0 until outroFrames) {
                    coroutineContext.ensureActive()
                    renderFrame("Finalizing trip video...") { c ->
                        drawVideoBackground(c, width, height, 0xFF0A1D24.toInt(), 0xFF1A4346.toInt())
                        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.WHITE
                            textSize = 60f
                            textAlign = Paint.Align.CENTER
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        }
                        c.drawText("Journey Complete", width / 2f, 250f, big)
                        val momentWord = if (moments.size == 1) "moment" else "moments"
                        val stats = "${String.format(Locale.US, "%.1f", session.totalDistanceKm)} km  ·  ${session.durationMinutes} min  ·  ${moments.size} $momentWord"
                        val pStats = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = 0xFF7BE3D9.toInt()
                            textSize = 34f
                            textAlign = Paint.Align.CENTER
                        }
                        c.drawText(stats, width / 2f, 330f, pStats)
                        val foot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = 0xFFD0DFE2.toInt()
                            textSize = 24f
                            textAlign = Paint.Align.CENTER
                        }
                        c.drawText("Created locally on-device with Roam Scout", width / 2f, 420f, foot)
                        drawSubtitleBar(c, width, height, sentences.lastOrNull().orEmpty())
                    }
                }

                drain(endOfStream = true)
            } finally {
                momentBitmaps.forEach { it?.recycle() }
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { surface?.release() }
                runCatching { if (muxerStarted) muxer?.stop() }
                runCatching { muxer?.release() }
            }

            if (!outFile.exists() || outFile.length() < 1024L) {
                runCatching { outFile.delete() }
                error("Video encoder produced an empty output file.")
            }
            saveToMediaStoreVideo(context, outFile, "RoamScout_${session.id}_Story.mp4")
            onProgress(1f, "Video story ready!")
            outFile
        }.onFailure {
            runCatching {
                storiesDir(context).listFiles()
                    ?.filter { it.name.startsWith("roam_story_${session.id}_") && it.length() < 1024L }
                    ?.forEach { f -> f.delete() }
            }
        }
    }

    private fun drawVideoBackground(c: Canvas, w: Int, h: Int, c1: Int, c2: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }

    private fun drawSubtitleBar(c: Canvas, w: Int, h: Int, text: String) {
        if (text.isBlank()) return
        val bar = RectF(72f, h - 118f, w - 72f, h - 34f)
        val pBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
        c.drawRoundRect(bar, 18f, 18f, pBg)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
        }
        drawWrappedText(c, text, 100f, h - 104f, w - 200, tp, 2)
    }

    private fun drawRouteCard(
        canvas: Canvas,
        rect: RectF,
        points: List<TourPointEntity>,
        moments: List<TourMomentEntity>,
        progress: Float = 1f
    ) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF132C33.toInt() }
        canvas.drawRoundRect(rect, 28f, 28f, bg)
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x18FFFFFF
            strokeWidth = 2f
        }
        for (i in 1..4) {
            val y = rect.top + (rect.height() / 5f) * i
            canvas.drawLine(rect.left + 20f, y, rect.right - 20f, y, grid)
        }

        val coords = (if (points.size >= 2) {
            points.map { it.lat to it.lon }
        } else {
            moments.map { it.lat to it.lon }
        }).filter { (lat, lon) -> lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0 }

        if (coords.isEmpty()) {
            val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF9FB8BD.toInt()
                textSize = 28f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Route path will appear as GPS points are recorded", rect.centerX(), rect.centerY(), txt)
            return
        }

        if (coords.size == 1) {
            val m = moments.firstOrNull()
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (m != null) categoryColorInt(m.category) else 0xFF7BE3D9.toInt() }
            val cx = rect.centerX()
            val cy = rect.centerY() - 12f
            canvas.drawCircle(cx, cy, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF })
            canvas.drawCircle(cx, cy, 13f, ring)
            canvas.drawCircle(cx, cy, 9f, dot)
            val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFCFD8DC.toInt()
                textSize = 24f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(m?.placeName ?: "1 stop logged", cx, cy + 48f, txt)
            return
        }

        val minLat = coords.minOf { it.first }
        val maxLat = coords.maxOf { it.first }
        val minLon = coords.minOf { it.second }
        val maxLon = coords.maxOf { it.second }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.004)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.004)
        val pad = 64f

        fun toX(lon: Double) = rect.left + pad + ((lon - minLon) / lonSpan).toFloat() * (rect.width() - pad * 2)
        fun toY(lat: Double) = rect.bottom - pad - ((lat - minLat) / latSpan).toFloat() * (rect.height() - pad * 2)

        val visibleCount = (coords.size * progress).toInt().coerceIn(1, coords.size)
        if (visibleCount >= 2) {
            val path = Path()
            coords.take(visibleCount).forEachIndexed { idx, (lat, lon) ->
                val x = toX(lon)
                val y = toY(lat)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF7BE3D9.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 8f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, linePaint)
        }

        val visibleMoments = (moments.size * progress).toInt().coerceIn(0, moments.size)
        moments.take(visibleMoments.coerceAtLeast(if (progress >= 0.99f) moments.size else 0))
            .filter { it.lat.isFinite() && it.lon.isFinite() && it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }
            .forEach { m ->
            val mx = toX(m.lon)
            val my = toY(m.lat)
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = categoryColorInt(m.category) }
            canvas.drawCircle(mx, my, 13f, ring)
            canvas.drawCircle(mx, my, 9f, dot)
        }
    }

    private fun drawMomentTile(
        context: Context,
        canvas: Canvas,
        rect: RectF,
        moment: TourMomentEntity
    ) {
        val catColor = categoryColorInt(moment.category)
        val bmp = decodeSampledBitmap(context, moment.photoUri, rect.width().toInt(), rect.height().toInt())
        if (bmp != null) {
            drawCenterCropBitmap(canvas, bmp, rect, zoom = 1f)
            bmp.recycle()
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    catColor, 0xFF14242A.toInt(), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, 24f, 24f, bg)
        }

        // Bottom scrim
        val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left, rect.bottom - 120f, rect.left, rect.bottom,
                Color.TRANSPARENT, 0xCC000000.toInt(), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, 24f, 24f, scrim)

        // Category pill sized dynamically to prevent text clipping
        val pillLabel = PlaceTypeVisuals.forPlace(moment.category, moment.subType).label.uppercase(Locale.US)
        val pillTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pillWidth = (pillTxt.measureText(pillLabel) + 32f).coerceAtMost(rect.width() - 32f)
        val pill = RectF(rect.left + 16f, rect.top + 16f, rect.left + 16f + pillWidth, rect.top + 56f)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = catColor }
        canvas.drawRoundRect(pill, 12f, 12f, pillPaint)
        canvas.drawText(pillLabel, pill.left + 16f, pill.top + 28f, pillTxt)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(canvas, moment.placeName, rect.left + 18f, rect.bottom - 76f, (rect.width() - 36f).toInt(), namePaint, 2)
    }

    private fun drawCenterCropBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, zoom: Float) {
        val save = canvas.save()
        val clipPath = Path().apply { addRoundRect(dst, 24f, 24f, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val dstRatio = dst.width() / dst.height()
        val srcRatio = bw / bh
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = bh * dstRatio / zoom
            val left = ((bw - cropW) / 2f).toInt()
            Rect(left, 0, (left + cropW).toInt(), bh.toInt())
        } else {
            val cropH = bw / dstRatio / zoom
            val top = ((bh - cropH) / 2f).toInt()
            Rect(0, top, bw.toInt(), (top + cropH).toInt())
        }
        canvas.drawBitmap(bmp, srcRect, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restoreToCount(save)
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Int,
        paint: TextPaint,
        maxLines: Int
    ) {
        if (text.isBlank() || maxWidth <= 0) return
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(6f, 1.28f)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun saveToMediaStoreImage(context: Context, file: File, displayName: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RoamScout")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = runCatching {
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } ?: error("Null MediaStore stream")
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            context.contentResolver.update(uri, ready, null, null)
        }.onFailure {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }

    private fun saveToMediaStoreVideo(context: Context, file: File, displayName: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/RoamScout")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = runCatching {
            context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } ?: error("Null MediaStore stream")
            val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            context.contentResolver.update(uri, ready, null, null)
        }.onFailure {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String): Boolean {
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                clipData = android.content.ClipData.newUri(context.contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
