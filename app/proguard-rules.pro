# oniPlayer ProGuard/R8 rules
# Performance optimization: strip debug/verbose/info logs from release builds
# Matches Poweramp/WAVORA best practice for battery and perf.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep MediaSession & FloatingLyrics services for background playback
-keep class com.example.playback.MusicPlaybackService { *; }
-keep class com.example.playback.FloatingLyricsService { *; }

# Keep Glance widget receivers and ActionCallbacks (instantiated reflectively by AppWidgetManager / Glance)
-keep class com.example.ui.widgets.glance.*WidgetReceiver { public <init>(); }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { public <init>(); *; }

# Keep Room entities
-keep class com.example.data.entity.** { *; }

# Keep Moshi adapters
-keep class com.example.data.api.**JsonAdapter { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}

# Media3 ships its own consumer/R8 rules; avoid keeping the entire library.
-dontwarn androidx.media3.**

