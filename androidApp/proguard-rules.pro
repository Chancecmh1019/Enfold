# JNA and Vosk use name-based native bindings. Keep those package names and
# members until the model-enabled profiles have their own optimization audit.
-keep class com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
