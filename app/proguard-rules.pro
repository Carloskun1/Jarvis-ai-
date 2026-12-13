# Reglas de ofuscación de DCM JARVIS.
# Se mantienen las clases usadas por Room y las anotaciones.
-keep class com.dcm.jarvis.data.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn okhttp3.**
-dontwarn okio.**
