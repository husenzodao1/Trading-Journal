# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keep,includedescriptorclasses class com.journal.app.**$$serializer { *; }
-keepclassmembers class com.journal.app.** { *** Companion; kotlinx.serialization.KSerializer serializer(...); }
# WebView JS bridge
-keepclassmembers class com.journal.app.ui.chart.ChartBridge { @android.webkit.JavascriptInterface <methods>; }
-dontwarn org.slf4j.**
