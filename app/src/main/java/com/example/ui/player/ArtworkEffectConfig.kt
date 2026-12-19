package com.example.ui.player

/**
 * User-selectable intensity for optional Now Playing artwork effects.
 * Preserves numeric ordinals (0, 1, 2) for backwards compatibility with existing DataStore/backups.
 */
enum class ArtworkEffectIntensity(val level: Int, val label: String) {
    OFF(0, "Off"),
    SUBTLE(1, "Subtle"),
    ENHANCED(2, "Enhanced");

    companion object {
        fun fromLevel(level: Int): ArtworkEffectIntensity = when (level) {
            0 -> OFF
            2 -> ENHANCED
            else -> SUBTLE
        }
    }
}

data class ArtworkEffectParams(
    val intensity: ArtworkEffectIntensity,
    val breathingEnabled: Boolean,
    val breathTargetScale: Float,
    val ambientGlowTopAlpha: Float,
    val ambientGlowMidAlpha: Float,
    val parallaxMaxPx: Float,
    val crossfadeDurationMs: Int
)

object ArtworkEffectConfig {
    /**
     * Resolves safe visual effect parameters respecting user intensity choice, playback state,
     * and system/app reduced-motion preferences.
     */
    fun resolve(
        intensityLevel: Int,
        isPlaying: Boolean,
        reduceMotion: Boolean
    ): ArtworkEffectParams {
        val intensity = ArtworkEffectIntensity.fromLevel(intensityLevel)
        if (intensity == ArtworkEffectIntensity.OFF) {
            return ArtworkEffectParams(
                intensity = intensity,
                breathingEnabled = false,
                breathTargetScale = 1.0f,
                ambientGlowTopAlpha = 0f,
                ambientGlowMidAlpha = 0f,
                parallaxMaxPx = 0f,
                crossfadeDurationMs = 0
            )
        }

        val allowMotion = !reduceMotion
        return when (intensity) {
            ArtworkEffectIntensity.OFF -> error("Unreachable")
            ArtworkEffectIntensity.SUBTLE -> ArtworkEffectParams(
                intensity = intensity,
                breathingEnabled = allowMotion && isPlaying,
                breathTargetScale = if (allowMotion && isPlaying) 1.02f else 1.0f,
                ambientGlowTopAlpha = 0.08f,
                ambientGlowMidAlpha = 0.14f,
                parallaxMaxPx = if (allowMotion && isPlaying) 6f else 0f,
                crossfadeDurationMs = if (allowMotion) 320 else 0
            )
            ArtworkEffectIntensity.ENHANCED -> ArtworkEffectParams(
                intensity = intensity,
                breathingEnabled = allowMotion && isPlaying,
                breathTargetScale = if (allowMotion && isPlaying) 1.038f else 1.0f,
                ambientGlowTopAlpha = 0.16f,
                ambientGlowMidAlpha = 0.24f,
                parallaxMaxPx = if (allowMotion && isPlaying) 12f else 0f,
                crossfadeDurationMs = if (allowMotion) 420 else 0
            )
        }
    }
}
