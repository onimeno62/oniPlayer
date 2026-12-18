package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Software stereo L/R balance processor for 16-bit PCM stereo output.
 * Zero hardware dependency — works identically on speakers, wired headsets, and Bluetooth.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class StereoBalanceAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var balance: Float = 0f

    fun setBalance(value: Float) {
        balance = value.coerceIn(-1f, 1f)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return if (inputAudioFormat.channelCount == 2 && inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val currentBalance = balance
        val out = replaceOutputBuffer(remaining)
        if (abs(currentBalance) < 0.005f) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val (leftGain, rightGain) = AudioTransitionMath.stereoBalanceGains(currentBalance)
        val frameCount = remaining / 4 // 2 channels * 2 bytes (16-bit)
        repeat(frameCount) {
            val leftSample = inputBuffer.short
            val rightSample = inputBuffer.short
            val scaledLeft = (leftSample * leftGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            val scaledRight = (rightSample * rightGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out.putShort(scaledLeft)
            out.putShort(scaledRight)
        }
        // Pass through any trailing odd bytes safely (defensive).
        while (inputBuffer.hasRemaining()) {
            out.put(inputBuffer.get())
        }
        out.flip()
    }
}
