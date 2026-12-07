# Preserve useful crash stack trace metadata
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Retrofit & OkHttp
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

# Room entities, DAOs, and Database
-keep class com.example.data.local.entities.** { *; }
-keep class com.example.data.local.database.SalahSlDatabase_Impl { *; }

# BroadcastReceivers & Home Screen Widget Provider
-keep class com.example.core.notifications.PrayerAlarmReceiver { *; }
-keep class com.example.core.notifications.PrayerRescheduleReceiver { *; }
-keep class com.example.feature.widget.SalahSlWidgetProvider { *; }
