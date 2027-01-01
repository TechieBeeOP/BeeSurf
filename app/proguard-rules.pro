# BeeSurf safe R8 / ProGuard rules (GeckoView + WebView JS + Room + Web3)
-keep class org.mozilla.** { *; }
-dontwarn org.mozilla.**
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.example.engine.** { *; }
-keep class com.example.wallet.** { *; }
-keep class com.example.data.db.** { *; }
-keep class com.example.data.prefs.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn dev.chrisbanes.haze.**
-dontwarn coil.**
