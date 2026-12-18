package com.example.ui.lyrics

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.entity.SongEntity
import com.example.ui.widgets.playback.WidgetPlaybackStateAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object LyricCardShareHelper {
    const val STYLE_ARTWORK_BLUR = 0
    const val STYLE_MINIMAL = 1
    const val STYLE_AMOLED = 2

    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350

    /**
     * Renders a crisp lyric card PNG to cacheDir/shared_lyrics and returns its FileProvider share intent.
     */
    suspend fun createShareIntent(
        context: Context,
        song: SongEntity,
        lines: List<String>,
        style: Int
    ): Intent? = withContext(Dispatchers.IO) {
        val cleanLines = lines.map { it.trim() }.filter { it.isNotEmpty() }.take(4)
        if (cleanLines.isEmpty()) return@withContext null

        val artwork = runCatching { WidgetPlaybackStateAdapter.loadArtworkBitmap(context, song.albumArtUri) }.getOrNull()
        val bitmap = renderCardBitmap(song, cleanLines, artwork, style)

        val dir = File(context.cacheDir, "shared_lyrics").apply { mkdirs() }
        // Clean old cards to keep cache tiny.
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { it.delete() }
        val file = File(dir, "oni_lyric_card_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "\"${cleanLines.joinToString(" / ")}\" — ${song.displayTitle} (${song.displayArtist})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(shareIntent, "Share Lyric Card")
    }

    private fun renderCardBitmap(
        song: SongEntity,
        lines: List<String>,
        artwork: Bitmap?,
        style: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        when (style) {
            STYLE_AMOLED -> {
                canvas.drawColor(Color.BLACK)
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(60, 255, 255, 255)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3f
                }
                canvas.drawRoundRect(RectF(44f, 44f, CARD_WIDTH - 44f, CARD_HEIGHT - 44f), 56f, 56f, borderPaint)
            }
            STYLE_MINIMAL -> {
                val bg = LinearGradient(
                    0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(),
                    intArrayOf(Color.rgb(245, 247, 252), Color.rgb(225, 232, 248)),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), Paint().apply { shader = bg })
            }
            else -> {
                // Artwork gradient / soft tinted backdrop
                if (artwork != null && !artwork.isRecycled) {
                    val src = Rect(0, 0, artwork.width, artwork.height)
                    val dst = Rect(0, 0, CARD_WIDTH, CARD_HEIGHT)
                    canvas.drawBitmap(artwork, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                    val scrim = LinearGradient(
                        0f, 0f, 0f, CARD_HEIGHT.toFloat(),
                        intArrayOf(Color.argb(175, 10, 12, 20), Color.argb(215, 10, 12, 20), Color.argb(240, 8, 9, 14)),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), Paint().apply { shader = scrim })
                } else {
                    val fallback = LinearGradient(
                        0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(),
                        intArrayOf(Color.rgb(26, 38, 72), Color.rgb(12, 16, 28)),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), Paint().apply { shader = fallback })
                }
            }
        }

        val isLight = style == STYLE_MINIMAL
        val primaryText = if (isLight) Color.rgb(18, 22, 34) else Color.WHITE
        val secondaryText = if (isLight) Color.rgb(86, 96, 120) else Color.argb(190, 225, 230, 245)
        val accent = Color.rgb(59, 115, 227)

        // Header: Artwork thumb + Title + Artist
        val pad = 92f
        val thumbSize = 132f
        val thumbRect = RectF(pad, 116f, pad + thumbSize, 116f + thumbSize)
        if (artwork != null && !artwork.isRecycled) {
            val save = canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(thumbRect, 26f, 26f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(artwork, Rect(0, 0, artwork.width, artwork.height), thumbRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(save)
        } else {
            val phPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
            canvas.drawRoundRect(thumbRect, 26f, 26f, phPaint)
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val metaX = pad + thumbSize + 34f
        canvas.drawText(song.displayTitle.take(28), metaX, 174f, titlePaint)
        canvas.drawText(song.displayArtist.take(34), metaX, 222f, artistPaint)

        // Accent quote bar
        val quoteBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRoundRect(RectF(pad, 360f, pad + 72f, 370f), 5f, 5f, quoteBarPaint)

        // Lyric block
        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            textSize = if (lines.size <= 2) 68f else 56f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val contentWidth = (CARD_WIDTH - pad * 2).toInt()
        val quoteText = lines.joinToString("\n\n")
        val layout = StaticLayout.Builder.obtain(quoteText, 0, quoteText.length, lyricPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1.12f)
            .build()

        canvas.save()
        val availableTop = 415f
        val availableBottom = CARD_HEIGHT - 190f
        val targetY = availableTop + ((availableBottom - availableTop) - layout.height).coerceAtLeast(0f) * 0.35f
        canvas.translate(pad, targetY)
        layout.draw(canvas)
        canvas.restore()

        // Footer watermark
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val albumLabel = song.displayAlbum.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) }
        val footerText = if (albumLabel != null) "oniPlayer  ·  $albumLabel" else "oniPlayer"
        canvas.drawText(footerText.take(46), pad, CARD_HEIGHT - 96f, footerPaint)

        return bitmap
    }
}
