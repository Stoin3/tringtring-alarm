# kotlinx.serialization: modellen worden als JSON opgeslagen
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep,includedescriptorclasses class com.tringtring.alarm.**$$serializer { *; }
-keepclassmembers class com.tringtring.alarm.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.tringtring.alarm.** { *; }
# WebView JS-brug voor de YouTube-speler
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
