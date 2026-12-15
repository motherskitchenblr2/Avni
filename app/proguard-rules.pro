# OmniRoute ProGuard & R8 Rules

# Preserve domain & Firestore DTO models (prevents stripping fields/constructors used by Firestore CustomClassMapper)
-keep class com.example.omniroute.data.model.** { *; }
-keepclassmembers class com.example.omniroute.data.model.** { *; }

# Preserve repository and engine
-keep class com.example.omniroute.data.repository.** { *; }
-keepclassmembers class com.example.omniroute.data.repository.** { *; }

# Firebase & Firestore annotations and reflection safety
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.ServerTimestamp *;
}
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.auth.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Kotlin Coroutines & Flow
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.coroutines.** {
    volatile <fields>;
}

# General Networking & JSON serialization safety
-dontwarn java.lang.invoke.**
-dontwarn javax.annotation.**

# Compose Runtime
-keep class androidx.compose.runtime.** { *; }
