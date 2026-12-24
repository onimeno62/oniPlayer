package com.example.ui.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Log
import androidx.core.content.FileProvider
import com.example.ui.library.components.ListeningStatsUi
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a shareable PNG listening-insights summary card into app cacheDir and opens
 * the Android share sheet via FileProvider (zero storage permissions required).
 */
object ListeningSummaryCardRenderer {
    private const val TAG = "ListeningSummaryCard"
    private const val WIDTH = 1080
    private const val HEIGHT = 1350

    fun renderBitmap(
        stats: ListeningStatsUi,
        primaryColor: Int,
        backgroundColor: Int,
        surfaceColor: Int,
        textPrimaryColor: Int,
        textSecondaryColor: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Atmospheric gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
                intArrayOf(backgroundColor, blendColor(backgroundColor, primaryColor, 0.22f), backgroundColor),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        // Soft accent orb
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            alpha = 50
        }
        canvas.drawCircle(WIDTH * 0.85f, HEIGHT * 0.16f, 260f, orbPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText("ONIPLAYER", 84f, 130f, titlePaint)

        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimaryColor
            textSize = 84f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText("Listening", 84f, 240f, headlinePaint)
        canvas.drawText("Insights", 84f, 330f, headlinePaint)

        // Hero total listening card
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceColor }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = primaryColor
            alpha = 90
        }
        val heroRect = RectF(84f, 390f, WIDTH - 84f, 600f)
        canvas.drawRoundRect(heroRect, 40f, 40f, cardPaint)
        canvas.drawRoundRect(heroRect, 40f, 40f, cardBorder)

        val heroValue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 96f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondaryColor
            textSize = 34f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimaryColor
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText(stats.totalListening, 136f, 515f, heroValue)
        canvas.drawText("Estimated listening time • ${stats.totalPlays} plays", 136f, 566f, labelPaint)

        // Stat grid rows
        val rows = listOf(
            "Top Artist" to (stats.topArtist ?: "None yet"),
            "Top Album" to (stats.topAlbum ?: "None yet"),
            "Top Genre" to (stats.topGenre ?: "None yet"),
            "Most Played" to (stats.mostPlayedTrack ?: "None yet"),
            "Active This Week" to "${stats.tracksThisWeek} tracks • ${stats.uniqueTracksPlayed} played overall",
            "Listening Streak" to "${stats.currentStreakDays} day${if (stats.currentStreakDays == 1) "" else "s"}"
        )
        var y = 665f
        rows.forEach { (label, rawVal) ->
            val rect = RectF(84f, y, WIDTH - 84f, y + 92f)
            canvas.drawRoundRect(rect, 24f, 24f, cardPaint)
            canvas.drawText(label, 124f, y + 36f, labelPaint.apply { textSize = 26f })
            val clipped = if (rawVal.length > 34) rawVal.take(33) + "…" else rawVal
            canvas.drawText(clipped, 124f, y + 74f, valuePaint.apply { textSize = 36f })
            y += 108f
        }

        return bitmap
    }

    fun shareSummaryCard(
        context: Context,
        stats: ListeningStatsUi,
        primaryColor: Int,
        backgroundColor: Int,
        surfaceColor: Int,
        textPrimaryColor: Int,
        textSecondaryColor: Int
    ) {
        val shareText = buildString {
            appendLine("My oniPlayer Listening Insights")
            appendLine("Time: ${stats.totalListening} (${stats.totalPlays} plays)")
            stats.topArtist?.let { appendLine("Top Artist: $it") }
            stats.topAlbum?.let { appendLine("Top Album: $it") }
            stats.topGenre?.let { appendLine("Top Genre: $it") }
            stats.mostPlayedTrack?.let { appendLine("Most Played: $it") }
            append("This week: ${stats.tracksThisWeek} tracks • Streak: ${stats.currentStreakDays}d")
        }
        try {
            val bitmap = renderBitmap(
                stats, primaryColor, backgroundColor, surfaceColor, textPrimaryColor, textSecondaryColor
            )
            val dir = File(context.cacheDir, "shared_stats").apply { mkdirs() }
            val file = File(dir, "oniplayer_insights.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bitmap.recycle()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Listening Insights"))
        } catch (e: Exception) {
            Log.e(TAG, "Falling back to text share for listening insights", e)
            val textIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            runCatching { context.startActivity(Intent.createChooser(textIntent, "Share Listening Insights")) }
        }
    }

    private fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val inv = 1f - r
        val a = ((from ushr 24) * inv + (to ushr 24) * r).toInt()
        val red = (((from shr 16) and 0xFF) * inv + ((to shr 16) and 0xFF) * r).toInt()
        val green = (((from shr 8) and 0xFF) * inv + ((to shr 8) and 0xFF) * r).toInt()
        val blue = ((from and 0xFF) * inv + (to and 0xFF) * r).toInt()
        return (a shl 24) or (red shl 16) or (green shl 8) or blue
    }
}
