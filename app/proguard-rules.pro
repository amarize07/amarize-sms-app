# Preserve line numbers for readable crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room database & generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# WorkManager workers instantiated by reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Android manifest components
-keep public class com.example.AmarizeApplication { *; }
-keep public class com.example.MainActivity { *; }
-keep public class com.example.telephony.receiver.* { *; }
-keep public class com.example.telephony.service.* { *; }

# Keep enum entries used by name serialization in DataStore / SharedPreferences / Room
-keepclassmembers enum com.example.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Coroutines / Biometric / DataStore safety
-dontwarn java.lang.instrument.**
-dontwarn org.slf4j.**
