# ProGuard / R8 configuration for ROYAL CHESS release APK and AAB builds.

# Preserve stack trace line numbers
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Preserve Royal Chess models, enums & Firebase serialization classes
-keep class com.example.data.firebase.** { *; }
-keepclassmembers class com.example.data.firebase.** { *; }
-keep class com.example.core.chess.model.** { *; }

# Firebase Auth, Cloud Firestore & Firebase Storage
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}

# Google Mobile Ads (AdMob)
-keep class com.google.android.gms.ads.** { *; }
-keep class com.google.ads.** { *; }
-dontwarn com.google.android.gms.ads.**

# Coil image loading
-keep class coil.** { *; }
-dontwarn coil.**

# Native WebRTC (Stream WebRTC Android)
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Unity Ads SDK
-keep class com.unity3d.** { *; }
-dontwarn com.unity3d.**

# Google Play Billing Library
-keep class com.android.billingclient.** { *; }
-dontwarn com.android.billingclient.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**
