# Keep Compose / Android / Protocol classes cleanly
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
