# Keep Room entities & WorkManager classes intact under R8
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keepclassmembers class * {
    @androidx.room.Entity <fields>;
}
