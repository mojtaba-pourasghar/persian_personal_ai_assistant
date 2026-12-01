# SQLCipher uses JNI
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }

# ONNX Runtime (JNI)
-keep class ai.onnxruntime.** { *; }
# Vosk + JNA (JNI / reflection)
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn java.awt.**
# Accessibility / notification services are referenced from the manifest
-keep class ir.alita.controller.service.** { *; }
