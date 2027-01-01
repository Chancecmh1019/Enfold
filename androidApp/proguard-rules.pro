# JNA and Vosk use name-based native bindings. Keep those package names and
# members until the model-enabled profiles have their own optimization audit.
-keep class com.sun.jna.** { *; }
-keep class org.vosk.** { *; }

# JNA 5.18.1 ships separate desktop-only window-handle helpers; its Platform
# disables AWT on Android. Vosk does not call these entry points. Match only
# the optional desktop types reported by R8, not the rest of java.awt.
-dontwarn java.awt.Component
-dontwarn java.awt.GraphicsEnvironment
-dontwarn java.awt.HeadlessException
-dontwarn java.awt.Window
