# Preserve crash stack trace metadata
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Retrofit & OkHttp
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*
-dontwarn okhttp3.**
-dontwarn okio.**

# Moshi JSON adapters & reflection safety
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}
-keep @com.squareup.moshi.JsonClass class *
-keep class **JsonAdapter { *; }
-keep class com.example.data.remote.dto.** { *; }

# Room entities, DAOs, and generated Database implementation
-keep class com.example.data.local.entities.** { *; }
-keep class com.example.data.local.dao.** { *; }
-keep class com.example.data.local.database.SalahSlDatabase_Impl { *; }

# Domain models used across serialization and DataStore mapping
-keep class com.example.domain.model.** { *; }

# BroadcastReceivers, Home Screen Widget Provider, Updater, and FileProvider
-keep class com.example.core.notifications.PrayerAlarmReceiver { *; }
-keep class com.example.core.notifications.PrayerRescheduleReceiver { *; }
-keep class com.example.core.update.** { *; }
-keep class com.example.feature.widget.SalahSlWidgetProvider { *; }
-keep class androidx.core.content.FileProvider { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
