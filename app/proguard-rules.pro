# talia proguard rules

# JNI bridge
-keep class com.talia.voice.native.TaliaNative { *; }
-keepclassmembers class com.talia.voice.native.TaliaNative { *; }

# kotlinx.serialization
-keepclassmembers class com.talia.voice.data.** { *; }
-keepclassmembers class com.talia.voice.engine.** { *; }
-dontwarn kotlinx.serialization.**
