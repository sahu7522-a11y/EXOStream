# Keep Media3 / ExoPlayer classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Keep WebView JavaScript bridge interface methods
-keepclassmembers class com.exo.stream.webview.ExoJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep Credential Manager / Google ID classes
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.android.gms.**

# Keep OkHttp / Coil
-dontwarn okhttp3.**
-dontwarn okio.**
