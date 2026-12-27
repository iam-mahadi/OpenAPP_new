# Room Database (targeted reflection keep; Room AAR bundles remaining consumer rules)
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *

# Shizuku reflection (Shizuku.newProcess) and UserService AIDL
-keepclassmembers class rikka.shizuku.Shizuku {
    public static *** newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**
-keep class * extends android.os.IInterface { *; }
-keep class com.studio.shizutools.shizuku.OpenAppShellService { *; }
-keep class com.studio.shizutools.shizuku.IOpenAppShellService** { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# Preserve line numbers for stack traces
-keepattributes SourceFile,LineNumberTable
