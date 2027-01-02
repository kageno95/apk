# === Shadow Tools — R8/ProGuard release rules (100% Native UI, no WebView) ===

# Keep manifest-declared components so Android can instantiate them in release builds.
-keep class com.shadowtools.app.MainActivity { *; }
-keep class com.shadowtools.app.AnimeActivity { *; }
-keep class com.shadowtools.app.AnimePlayerActivity { *; }
-keep class com.shadowtools.app.ClipboardReaderActivity { *; }
-keep class com.shadowtools.app.FloatingTikTokService { *; }
-keep class com.shadowtools.app.TikTokAccessibilityService { *; }

# Keep org.json classes used by ShadowApi for API response parsing.
-keep class org.json.** { *; }
-dontwarn org.json.**

# Strip verbose/debug/info/warn logs in release builds.
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static *** w(...);
}

# Aggressive shrinking and obfuscation to make reverse-engineering harder.
-renamesourcefileattribute ""
-repackageclasses ''
-allowaccessmodification
-overloadaggressively
