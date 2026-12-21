# ProGuard / R8 rules for Revise & Revise Enhanced
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
