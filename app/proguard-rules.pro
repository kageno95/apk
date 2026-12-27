# === Shadow Tools — R8/ProGuard release rules ===
# Tujuan: minify + shrink senormal mungkin, TANPA merusak jembatan WebView<->Native
# (window.ShadowNative.apiCall dari native-bridge.js memanggil method ini lewat
# refleksi internal WebView — kalau nama method/class ini di-rename oleh R8,
# "ShadowNative is not a function" dan seluruh app rusak total).
-keepclassmembers class com.shadowtools.app.MainActivity$ShadowNativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keepattributes *Annotation*

# Obfuscate nama kelas lain (ShadowApi, MainActivity sendiri) boleh dirapikan R8,
# ini hanya menjaga agar reflection WebView tidak putus.
-keep class com.shadowtools.app.MainActivity { *; }

# org.json dipakai luas untuk parsing response API — jaga agar tidak di-strip.
-keep class org.json.** { *; }
-dontwarn org.json.**

# Hilangkan log debug di release (sesuai checklist: hapus Log.v/d/i/w/e).
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static *** w(...);
}

# Perkecil file & samarkan source map/line number asli.
-renamesourcefileattribute ""
-repackageclasses ''
-allowaccessmodification
-overloadaggressively
