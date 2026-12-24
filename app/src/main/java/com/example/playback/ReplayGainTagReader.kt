package com.example.playback

import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.charset.Charset

/**
 * Embedded ReplayGain tag values parsed from local audio files.
 */
data class ReplayGainTags(
    val trackGainDb: Float? = null,
    val albumGainDb: Float? = null,
    val trackPeak: Float? = null,
    val albumPeak: Float? = null
) {
    val isEmpty: Boolean
        get() = trackGainDb == null && albumGainDb == null && trackPeak == null && albumPeak == null
}

/**
 * Lightweight, zero-dependency reader for embedded ReplayGain tags in FLAC (Vorbis comments)
 * and MP3/ID3v2 (`TXXX` frames). Falls back safely to [AudioTransitionMath.replayGainMultiplier]
 * when tags are absent or unreadable.
 */
object ReplayGainTagReader {
    private const val MAX_HEADER_BYTES = 2 * 1024 * 1024 // 2 MB cap so large embedded art cannot OOM
    private const val FLAC_BLOCK_VORBIS_COMMENT = 4

    fun readFromFile(filePath: String?): ReplayGainTags {
        if (filePath.isNullOrBlank() || filePath.startsWith("content://")) return ReplayGainTags()
        val file = File(filePath)
        if (!file.isFile || !file.canRead()) return ReplayGainTags()
        return runCatching {
            FileInputStream(file).use { input ->
                val magic = ByteArray(4)
                val read = readFully(input, magic)
                if (read < 3) return@use ReplayGainTags()
                when {
                    read >= 4 && magic[0] == 'f'.code.toByte() && magic[1] == 'L'.code.toByte() &&
                        magic[2] == 'a'.code.toByte() && magic[3] == 'C'.code.toByte() -> readFlacAfterMagic(input)
                    magic[0] == 'I'.code.toByte() && magic[1] == 'D'.code.toByte() &&
                        magic[2] == '3'.code.toByte() -> readId3v2AfterMagic(magic, read, input)
                    else -> ReplayGainTags()
                }
            }
        }.getOrDefault(ReplayGainTags())
    }

    fun resolveMultiplier(
        mode: Int,
        tags: ReplayGainTags?,
        format: String?,
        bitrate: Int
    ): Float {
        if (mode == 0) return 1f
        if (tags != null && !tags.isEmpty) {
            val (gainDb, peak) = when (mode) {
                1 -> (tags.trackGainDb ?: tags.albumGainDb) to (tags.trackPeak ?: tags.albumPeak ?: 1f)
                2 -> (tags.albumGainDb ?: tags.trackGainDb) to (tags.albumPeak ?: tags.trackPeak ?: 1f)
                else -> return 1f
            }
            if (gainDb != null) {
                return AudioTransitionMath.replayGainDbToMultiplier(gainDb, preampDb = 0f, peak = peak)
            }
        }
        return AudioTransitionMath.replayGainMultiplier(mode = mode, format = format, bitrate = bitrate)
    }

    internal fun parseGainDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace(Regex("(?i)\\s*db\\s*$"), "")
            .replace(',', '.')
            .trim()
        return cleaned.toFloatOrNull()?.takeIf { it.isFinite() && it in -60f..60f }
    }

    internal fun parsePeak(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(',', '.')
        return cleaned.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f && it <= 10f }
    }

    internal fun parseKeyValuePairs(pairs: Iterable<Pair<String, String>>): ReplayGainTags {
        var trackGain: Float? = null
        var albumGain: Float? = null
        var trackPeak: Float? = null
        var albumPeak: Float? = null
        for ((rawKey, rawValue) in pairs) {
            when (rawKey.trim().uppercase()) {
                "REPLAYGAIN_TRACK_GAIN" -> trackGain = parseGainDb(rawValue) ?: trackGain
                "REPLAYGAIN_ALBUM_GAIN" -> albumGain = parseGainDb(rawValue) ?: albumGain
                "REPLAYGAIN_TRACK_PEAK" -> trackPeak = parsePeak(rawValue) ?: trackPeak
                "REPLAYGAIN_ALBUM_PEAK" -> albumPeak = parsePeak(rawValue) ?: albumPeak
            }
        }
        return ReplayGainTags(trackGain, albumGain, trackPeak, albumPeak)
    }

    internal fun parseVorbisCommentBlock(block: ByteArray): ReplayGainTags {
        if (block.size < 8) return ReplayGainTags()
        var pos = 0
        val vendorLen = readIntLe(block, pos)
        pos += 4
        if (vendorLen < 0 || pos + vendorLen + 4 > block.size) return ReplayGainTags()
        pos += vendorLen
        val count = readIntLe(block, pos)
        pos += 4
        if (count <= 0 || count > 4096) return ReplayGainTags()
        val pairs = ArrayList<Pair<String, String>>(minOf(count, 32))
        repeat(count) {
            if (pos + 4 > block.size) return@repeat
            val len = readIntLe(block, pos)
            pos += 4
            if (len < 0 || pos + len > block.size) return@repeat
            val entry = String(block, pos, len, Charsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0) {
                pairs.add(entry.substring(0, eq) to entry.substring(eq + 1))
            }
        }
        return parseKeyValuePairs(pairs)
    }

    internal fun parseId3v2Frames(data: ByteArray, versionMajor: Int): ReplayGainTags {
        val pairs = ArrayList<Pair<String, String>>()
        var pos = 0
        while (pos + 10 <= data.size) {
            if (data[pos] == 0.toByte()) break // padding
            val frameId = String(data, pos, 4, Charsets.ISO_8859_1)
            val frameSize = if (versionMajor >= 4) {
                readSyncSafeInt(data, pos + 4)
            } else {
                readIntBe(data, pos + 4)
            }
            pos += 10
            if (frameSize <= 0 || pos + frameSize > data.size) break
            if (frameId == "TXXX") {
                val frame = data.copyOfRange(pos, pos + frameSize)
                decodeTxxx(frame)?.let(pairs::add)
            }
            pos += frameSize
        }
        return parseKeyValuePairs(pairs)
    }

    private fun readFlacAfterMagic(input: InputStream): ReplayGainTags {
        var bytesRead = 0
        val header = ByteArray(4)
        while (bytesRead < MAX_HEADER_BYTES) {
            if (readFully(input, header) < 4) break
            bytesRead += 4
            val isLast = (header[0].toInt() and 0x80) != 0
            val type = header[0].toInt() and 0x7F
            val length = ((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)
            if (length < 0 || bytesRead + length > MAX_HEADER_BYTES) break
            if (type == FLAC_BLOCK_VORBIS_COMMENT) {
                val block = ByteArray(length)
                if (readFully(input, block) < length) break
                return parseVorbisCommentBlock(block)
            } else {
                skipFully(input, length.toLong())
            }
            bytesRead += length
            if (isLast) break
        }
        return ReplayGainTags()
    }

    private fun readId3v2AfterMagic(magic: ByteArray, magicRead: Int, input: InputStream): ReplayGainTags {
        val rest = ByteArray(10 - magicRead)
        if (readFully(input, rest) < rest.size) return ReplayGainTags()
        val header = magic.copyOf(magicRead) + rest
        val versionMajor = header[3].toInt() and 0xFF
        if (versionMajor !in 3..4) return ReplayGainTags()
        val tagSize = readSyncSafeInt(header, 6)
        if (tagSize <= 0) return ReplayGainTags()
        val flags = header[5].toInt() and 0xFF
        val hasExtendedHeader = (flags and 0x40) != 0
        val toRead = minOf(tagSize, MAX_HEADER_BYTES)
        val payload = ByteArray(toRead)
        val actual = readFully(input, payload)
        if (actual < 10) return ReplayGainTags()
        val slice = if (actual < payload.size) payload.copyOf(actual) else payload
        val startOffset = if (hasExtendedHeader && slice.size >= 4) {
            val extSize = if (versionMajor >= 4) readSyncSafeInt(slice, 0) else readIntBe(slice, 0) + 4
            extSize.coerceIn(0, slice.size)
        } else 0
        return parseId3v2Frames(slice.copyOfRange(startOffset, slice.size), versionMajor)
    }

    private fun decodeTxxx(frame: ByteArray): Pair<String, String>? {
        if (frame.size < 2) return null
        val encoding = frame[0].toInt() and 0xFF
        val (charset, isDoubleByteNull) = when (encoding) {
            0 -> Charsets.ISO_8859_1 to false
            1 -> Charsets.UTF_16 to true
            2 -> Charsets.UTF_16BE to true
            3 -> Charsets.UTF_8 to false
            else -> return null
        }
        val body = frame.copyOfRange(1, frame.size)
        val sepIndex = findNullTerminator(body, isDoubleByteNull) ?: return null
        val sepLen = if (isDoubleByteNull) 2 else 1
        val descBytes = body.copyOfRange(0, sepIndex)
        val valueStart = (sepIndex + sepLen).coerceAtMost(body.size)
        val valueBytes = body.copyOfRange(valueStart, body.size)
        val desc = decodeText(descBytes, charset).trim('\u0000', ' ')
        val value = decodeText(valueBytes, charset).trim('\u0000', ' ')
        return if (desc.isNotEmpty() && value.isNotEmpty()) desc to value else null
    }

    private fun findNullTerminator(bytes: ByteArray, doubleByte: Boolean): Int? {
        if (!doubleByte) {
            val idx = bytes.indexOf(0)
            return idx.takeIf { it >= 0 }
        }
        var i = 0
        while (i + 1 < bytes.size) {
            if (bytes[i] == 0.toByte() && bytes[i + 1] == 0.toByte()) return i
            i += 2
        }
        return null
    }

    private fun decodeText(bytes: ByteArray, charset: Charset): String =
        runCatching { String(bytes, charset) }.getOrDefault("")

    private fun readIntLe(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun readIntBe(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun readSyncSafeInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)

    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = input.read(buffer, total, buffer.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (input.read() == -1) throw EOFException()
                remaining--
            }
        }
    }
}
