# Preserve Firestore data models (serialized/deserialized via reflection)
-keep class com.example.data.** { *; }
-keepclassmembers class com.example.data.** { *; }

# Preserve WebRTC native/JNI classes
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Preserve Firebase & Credentials reflection
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
