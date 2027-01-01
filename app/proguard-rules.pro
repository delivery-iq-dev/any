-keep class com.vybe.audio.core.model.** { *; }
-keep class com.vybe.audio.data.local.entity.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-dontwarn androidx.media3.**
