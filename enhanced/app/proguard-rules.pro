# ProGuard / R8 release rules for Revise & Revise Enhanced

# Keep Room generated database, entities, DAOs, and migrations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# Keep WorkManager workers instantiated by reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep AppWidgetProvider receiver
-keep public class * extends android.appwidget.AppWidgetProvider {
    public <init>();
}

# Suppress optional OkHttp platform/JVM warnings on Android release builds
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep native llama.cpp Kotlin/JNI wrapper classes for on-device GGUF inference
-keep class org.nehuatl.llamacpp.** { *; }
-dontwarn org.nehuatl.llamacpp.**

# Preserve source line numbers for readable crash reports without retaining local vars
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
