package com.example.ui.widgets.playback

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.MainActivity
import com.example.data.database.OniDatabase
import com.example.playback.OniAudioEngine
import com.example.playback.PlaybackState
import com.example.playback.RepeatMode
import com.example.ui.lyrics.LyricsHelper
import com.example.ui.widgets.core.OniWidgetPlaybackState
import com.example.ui.widgets.core.OniWidgetQueueItem
import java.io.File
import java.io.InputStream
import java.util.LinkedHashMap

/** Adapter between the single playback state source and widget rendering/actions. */
object WidgetPlaybackStateAdapter {
    private const val MAX_ARTWORK_CACHE_ENTRIES = 8
    private const val MAX_DECODE_DIMENSION = 512

    private val artworkCache = object : LinkedHashMap<String, Bitmap>(
        MAX_ARTWORK_CACHE_ENTRIES,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Bitmap>?
        ): Boolean = size > MAX_ARTWORK_CACHE_ENTRIES
    }

    fun fromPlaybackState(state: PlaybackState, lyricOffsetMs: Int = 0): OniWidgetPlaybackState {
        val song = state.currentSong
        val effectivePos = (state.positionMs + lyricOffsetMs).coerceAtLeast(0L)
        val (currentLyric, prevLyric, nextLyric) =
            resolveLyrics(song?.lyrics, effectivePos)

        val queue = state.queue
        val currentIdx = if (song != null) queue.indexOfFirst { it.id == song.id } else -1
        val previewItems = if (currentIdx >= 0) {
            queue.drop(currentIdx).take(5).mapIndexed { offset, s ->
                OniWidgetQueueItem(
                    songId = s.id,
                    title = s.displayTitle,
                    artist = s.displayArtist,
                    isCurrent = offset == 0
                )
            }
        } else {
            queue.take(5).map { s ->
                OniWidgetQueueItem(
                    songId = s.id,
                    title = s.displayTitle,
                    artist = s.displayArtist,
                    isCurrent = s.id == song?.id
                )
            }
        }

        return OniWidgetPlaybackState(
            songId = song?.id,
            title = song?.displayTitle ?: "No track playing",
            artist = song?.displayArtist ?: "oniPlayer",
            album = song?.displayAlbum ?: "",
            albumArtworkUri = song?.albumArtUri,
            isPlaying = state.isPlaying,
            positionMs = state.positionMs.coerceAtLeast(0L),
            durationMs = state.durationMs.coerceAtLeast(0L),
            isShuffle = state.shuffleEnabled,
            isRepeat = state.repeatMode == RepeatMode.ONE,
            repeatMode = state.repeatMode,
            isFavorite = song?.isFavorite ?: false,
            delayCountdownSeconds = state.autoNextCountdownSeconds?.takeIf { it > 0 },
            activeLyric = currentLyric,
            previousLyric = prevLyric,
            nextLyric = nextLyric,
            hasLyrics = !song?.lyrics.isNullOrBlank(),
            queuePreview = previewItems
        )
    }

    private fun resolveLyrics(
        rawLyrics: String?,
        positionMs: Long
    ): Triple<String?, String?, String?> {
        if (rawLyrics.isNullOrBlank()) return Triple(null, null, null)

        if (LyricsHelper.isSynced(rawLyrics)) {
            val lines = LyricsHelper.parseLrc(rawLyrics).filter { it.text.isNotBlank() }
            if (lines.isEmpty()) return Triple(null, null, null)
            val activeIdx = LyricsHelper.getActiveLineIndex(lines, positionMs)
            return Triple(
                lines.getOrNull(activeIdx)?.text,
                lines.getOrNull(activeIdx - 1)?.text,
                lines.getOrNull(activeIdx + 1)?.text
            )
        }

        val lines = rawLyrics.lines()
            .map(String::trim)
            .filter(String::isNotEmpty)
        return Triple(lines.getOrNull(0), null, lines.getOrNull(1))
    }

    private fun openStream(context: Context, uriString: String): InputStream? {
        val uri = Uri.parse(uriString)
        return when {
            uriString.startsWith("content://") ->
                context.contentResolver.openInputStream(uri)
            uriString.startsWith("file://") ->
                uri.path?.let { File(it).inputStream() }
            File(uriString).exists() ->
                File(uriString).inputStream()
            else -> null
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val longest = maxOf(width, height)
        while ((longest / inSampleSize) > maxDim) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun loadArtworkBitmap(context: Context, uriString: String?): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        synchronized(artworkCache) {
            artworkCache[uriString]?.let { if (!it.isRecycled) return it }
        }

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uriString)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val sampleSize = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DECODE_DIMENSION)
            } else 2

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            openStream(context, uriString)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)?.let { raw ->
                    val longest = maxOf(raw.width, raw.height)
                    val capped = if (longest > MAX_DECODE_DIMENSION) {
                        val scale = MAX_DECODE_DIMENSION.toFloat() / longest
                        val scaled = Bitmap.createScaledBitmap(
                            raw,
                            (raw.width * scale).toInt().coerceAtLeast(1),
                            (raw.height * scale).toInt().coerceAtLeast(1),
                            true
                        )
                        if (scaled != raw) raw.recycle()
                        scaled
                    } else {
                        raw
                    }
                    synchronized(artworkCache) {
                        artworkCache[uriString] = capped
                    }
                    capped
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun createOpenAppIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun togglePlayPause(context: Context) {
        OniAudioEngine.getInstance(context).togglePlayPause()
    }

    fun skipNext(context: Context) = OniAudioEngine.getInstance(context).skipNext()
    fun skipPrevious(context: Context) = OniAudioEngine.getInstance(context).skipPrevious()
    fun toggleShuffle(context: Context) = OniAudioEngine.getInstance(context).toggleShuffle()
    fun toggleRepeat(context: Context) = OniAudioEngine.getInstance(context).toggleRepeat()

    suspend fun toggleFavorite(context: Context) {
        val engine = OniAudioEngine.getInstance(context)
        val song = engine.state.value.currentSong ?: return
        val db = OniDatabase.getDatabase(context.applicationContext)
        val latest = db.songDao().getSongById(song.id) ?: song
        val updated = latest.copy(isFavorite = !latest.isFavorite)
        db.songDao().updateSong(updated)
        engine.updateCurrentSongMetadata(updated)
    }

    fun playQueueSong(context: Context, songId: String) {
        val engine = OniAudioEngine.getInstance(context)
        val queue = engine.state.value.queue
        val idx = queue.indexOfFirst { it.id == songId }
        if (idx >= 0) {
            engine.setPlaylist(queue, idx, playImmediately = true)
        }
    }
}
