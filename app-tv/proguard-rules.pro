# Preserve Retrofit generic return signatures and annotations for R8
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# Preserve Gson DTO models used by Drive API v3 and TMDB API v3
-keep class com.drivevue.core.network.drive.model.** { *; }
-keep class com.drivevue.core.network.tmdb.model.** { *; }
-keep class com.drivevue.core.common.model.** { *; }
-keep class com.drivevue.core.database.entity.** { *; }

# Keep WorkManager worker instantiated by reflection
-keepclassmembers class com.drivevue.tv.sync.DriveLibrarySyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# OkHttp / Okio optional JDK checks
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn okhttp3.**
-dontwarn okio.**
