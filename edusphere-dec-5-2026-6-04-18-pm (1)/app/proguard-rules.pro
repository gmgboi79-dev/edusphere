# EduSphere Production ProGuard / R8 Rules
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve @Keep models & Firestore serialized data classes
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.data.** {
    <fields>;
    <init>(...);
}

# Firebase Firestore & Auth reflection serialization
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# ML Kit Face Detection & CameraX
-keep class com.google.mlkit.vision.face.** { *; }
-dontwarn com.google.mlkit.vision.face.**
-keep class androidx.camera.** { *; }

# Google Identity Services & Jetpack Credential Manager
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**

# Firebase App Check (Play Integrity & Debug)
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.android.play.core.integrity.** { *; }
-dontwarn com.google.android.play.core.**

# Firebase AI Logic & Serialization
-keep class com.google.firebase.ai.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Coil image loader
-keep class coil.** { *; }
-dontwarn coil.**
