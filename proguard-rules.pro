-keep class com.tmax530.dz.UnityAdsBridge { *; }
-keepclassmembers class com.tmax530.dz.UnityAdsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn com.unity3d.**
