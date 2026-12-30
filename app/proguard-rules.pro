# === Shadow Tools — R8/ProGuard release rules (100% Native UI, no WebView) ===

# Keep launcher activity class name so AndroidManifest.xml can instantiate it.
-keep class com.shadowtools.app.MainActivity { *; }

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
