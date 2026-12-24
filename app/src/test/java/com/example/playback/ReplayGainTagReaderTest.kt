package com.example.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class ReplayGainTagReaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseGainDb_handlesUnitsSignsAndRejectsGarbage() {
        assertEquals(-6.42f, ReplayGainTagReader.parseGainDb("-6.42 dB")!!, 0.001f)
        assertEquals(1.5f, ReplayGainTagReader.parseGainDb("+1.5 DB")!!, 0.001f)
        assertEquals(-3.25f, ReplayGainTagReader.parseGainDb("-3,25 dB")!!, 0.001f)
        assertNull(ReplayGainTagReader.parseGainDb("not-a-gain"))
        assertNull(ReplayGainTagReader.parseGainDb("NaN dB"))
        assertNull(ReplayGainTagReader.parseGainDb(""))
    }

    @Test
    fun parsePeak_validatesPositiveRange() {
        assertEquals(0.985f, ReplayGainTagReader.parsePeak("0.985")!!, 0.0001f)
        assertNull(ReplayGainTagReader.parsePeak("0.0"))
        assertNull(ReplayGainTagReader.parsePeak("-0.5"))
        assertNull(ReplayGainTagReader.parsePeak("abc"))
    }

    @Test
    fun readFromFlacFile_parsesVorbisCommentReplayGainTags() {
        val commentBlock = buildVorbisCommentBlock(
            listOf(
                "TITLE=Night Drive",
                "REPLAYGAIN_TRACK_GAIN=-5.20 dB",
                "REPLAYGAIN_TRACK_PEAK=0.950",
                "REPLAYGAIN_ALBUM_GAIN=-3.10 dB",
                "REPLAYGAIN_ALBUM_PEAK=0.990"
            )
        )
        val flac = tempFolder.newFile("track.flac")
        ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(Charsets.ISO_8859_1))
            // Last-metadata-block flag (0x80) | VORBIS_COMMENT type (4)
            write(0x84)
            write((commentBlock.size shr 16) and 0xFF)
            write((commentBlock.size shr 8) and 0xFF)
            write(commentBlock.size and 0xFF)
            write(commentBlock)
            flac.writeBytes(toByteArray())
        }

        val tags = ReplayGainTagReader.readFromFile(flac.absolutePath)
        assertNotNull(tags.trackGainDb)
        assertEquals(-5.20f, tags.trackGainDb!!, 0.001f)
        assertEquals(0.95f, tags.trackPeak!!, 0.001f)
        assertEquals(-3.10f, tags.albumGainDb!!, 0.001f)
        assertEquals(0.99f, tags.albumPeak!!, 0.001f)
    }

    @Test
    fun readFromId3v2File_parsesTxxxReplayGainFrames() {
        val frame1 = buildTxxxFrame("REPLAYGAIN_TRACK_GAIN", "-7.00 dB", utf8 = true)
        val frame2 = buildTxxxFrame("REPLAYGAIN_TRACK_PEAK", "0.92", utf8 = false)
        val payload = frame1 + frame2

        val mp3 = tempFolder.newFile("track.mp3")
        ByteArrayOutputStream().apply {
            write("ID3".toByteArray(Charsets.ISO_8859_1))
            write(4) // ID3v2.4
            write(0)
            write(0)
            writeSyncSafe(this, payload.size)
            write(payload)
            mp3.writeBytes(toByteArray())
        }

        val tags = ReplayGainTagReader.readFromFile(mp3.absolutePath)
        assertEquals(-7.00f, tags.trackGainDb!!, 0.001f)
        assertEquals(0.92f, tags.trackPeak!!, 0.001f)
    }

    @Test
    fun resolveMultiplier_prefersEmbeddedTagsAndFallsBackWhenMissing() {
        val tags = ReplayGainTags(trackGainDb = -6.0f, albumGainDb = -2.0f, trackPeak = 1.0f, albumPeak = 1.0f)
        val off = ReplayGainTagReader.resolveMultiplier(0, tags, "FLAC", 1411)
        val track = ReplayGainTagReader.resolveMultiplier(1, tags, "FLAC", 1411)
        val album = ReplayGainTagReader.resolveMultiplier(2, tags, "FLAC", 1411)
        val fallback = ReplayGainTagReader.resolveMultiplier(1, null, "FLAC", 1411)

        assertEquals(1f, off, 0.0001f)
        assertTrue("Track gain should attenuate more than album gain", track < album)
        assertEquals(0.501f, track, 0.02f)
        assertEquals(AudioTransitionMath.replayGainMultiplier(1, "FLAC", 1411), fallback, 0.0001f)
    }

    private fun buildVorbisCommentBlock(comments: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        writeIntLe(out, 4)
        out.write("test".toByteArray(Charsets.UTF_8))
        writeIntLe(out, comments.size)
        comments.forEach { entry ->
            val bytes = entry.toByteArray(Charsets.UTF_8)
            writeIntLe(out, bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    private fun buildTxxxFrame(desc: String, value: String, utf8: Boolean): ByteArray {
        val cs = if (utf8) Charsets.UTF_8 else Charsets.ISO_8859_1
        val body = ByteArrayOutputStream().apply {
            write(if (utf8) 3 else 0)
            write(desc.toByteArray(cs))
            write(0)
            write(value.toByteArray(cs))
        }.toByteArray()
        return ByteArrayOutputStream().apply {
            write("TXXX".toByteArray(Charsets.ISO_8859_1))
            writeSyncSafe(this, body.size)
            write(0)
            write(0)
            write(body)
        }.toByteArray()
    }

    private fun writeIntLe(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 24) and 0xFF)
    }

    private fun writeSyncSafe(out: ByteArrayOutputStream, v: Int) {
        out.write((v shr 21) and 0x7F)
        out.write((v shr 14) and 0x7F)
        out.write((v shr 7) and 0x7F)
        out.write(v and 0x7F)
    }
}
