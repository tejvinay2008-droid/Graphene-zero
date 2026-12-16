# ProGuard / R8 Rules for Graphene Music (Android 8 - Android 17)
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-dontwarn javax.annotation.**
-dontwarn sun.misc.Unsafe
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn java.lang.invoke.StringConcatFactory

# AndroidX Media3 (ExoPlayer, MediaSessionService, MediaController)
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keepclassmembers class * implements androidx.media3.common.Player$Listener { *; }
-keepclassmembers class * implements androidx.media3.session.MediaSession$Callback { *; }

# Android AudioFX Hardware Equalizer / BassBoost / LoudnessEnhancer
-keep class android.media.audiofx.** { *; }
-keep class com.echo.musicplayer.audiofx.** { *; }

# App Entrypoints, Services, Models & Platform Bridges
-keep class com.echo.musicplayer.MainActivity { *; }
-keep class com.echo.musicplayer.playback.** { *; }
-keep class com.echo.musicplayer.model.** { *; }
-keep class com.echo.musicplayer.ai.model.** { *; }
-keep class com.echo.musicplayer.ai.util.** { *; }
-keep class com.echo.musicplayer.platform.** { *; }
-keep class com.echo.musicplayer.scanner.** { *; }
-keep class com.echo.musicplayer.domain.** { *; }
-keep class com.echo.musicplayer.network.** { *; }
-keep class com.echo.musicplayer.data.local.** { *; }
-keep class com.echo.musicplayer.downloads.** { *; }
-keep class com.echo.musicplayer.player.** { *; }
-keep class com.echo.musicplayer.di.** { *; }
-keep class com.echo.musicplayer.music.** { *; }

# Kotlin Coroutines, Compose & Serialization / Reflection Safety
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# Optional third-party libraries (Coil, Room, Gson, Kotlinx Serialization) if bundled by dependencies
-dontwarn coil.**
-dontwarn androidx.room.**
-dontwarn com.google.gson.**
-keep class coil.** { *; }
-keep class androidx.room.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }
-keep class com.google.gson.** { *; }
-keepattributes EnclosingMethod,Signature
-keep,allowobfuscation,allowshrinking interface kotlinx.serialization.KSerializer
-keepclassmembers class kotlinx.serialization.json.** { *; }
-dontwarn kotlinx.serialization.**

# Retrofit 2, OkHttp, and WorkManager
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation,allowshrinking class retrofit2.Response { *; }
-keep class com.echo.musicplayer.network.dto.** { *; }
-keepclassmembers class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

