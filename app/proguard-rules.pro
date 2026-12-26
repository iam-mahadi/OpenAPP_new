# Room Database rules
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase {
    *;
}
-keep class **_Impl {
    *;
}
-keep class com.studio.shizutools.data.db.** { *; }
-keep class com.studio.shizutools.data.repository.** { *; }
-keep class com.studio.shizutools.data.preferences.** { *; }

-keepclassmembers class * {
    @androidx.room.Dao *;
    @androidx.room.Database *;
    @androidx.room.Entity *;
}

# Shizuku API & Provider
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-keepinterface rikka.shizuku.** { *; }
-keepinterface moe.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# DataStore
-keep class androidx.datastore.** { *; }
-keep interface androidx.datastore.** { *; }

# AIDL, Services & Shizuku
-keep class * extends android.os.IInterface { *; }
-keep class com.studio.shizutools.shizuku.** { *; }
-keep class com.studio.shizutools.service.** { *; }

# Preserve line numbers for stack traces
-keepattributes SourceFile,LineNumberTable
