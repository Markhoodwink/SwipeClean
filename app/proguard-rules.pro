# SwipeClean ProGuard / R8 rules

# Preserve Room entities, DAOs, database implementations, and converters
-keep class ru.markkun.swipeclean.core.database.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *
-dontwarn androidx.room.paging.**

# Preserve WorkManager worker constructors instantiated via reflection
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Kotlin Coroutines (standard R8 rules)
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**

# ML Kit / Google Play Services optional transports & annotations
-dontwarn com.google.android.datatransport.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn com.google.j2objc.annotations.**

# Coil & Compose reflection entry points
-keep class coil.util.** { *; }
-dontwarn coil.**
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}
