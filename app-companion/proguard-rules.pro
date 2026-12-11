# Preserve Retrofit/Gson signatures and annotations
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# Keep common token/account and pairing models
-keep class com.drivevue.core.common.model.** { *; }

# OkHttp / Okio optional JDK checks
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn okhttp3.**
-dontwarn okio.**
