# ---------------------------------------------------------------------------
# BallpensaExam: R8 / ProGuard rules for the release build
# Put this file at: app/proguard-rules.pro
# ---------------------------------------------------------------------------

# --- JavaMail (email results) ----------------------------------------------
# JavaMail finds its SMTP sender, message handlers and charset tables by NAME,
# through files in META-INF (javamail.providers, mailcap, ...). R8 cannot see
# that, so it removes or renames the classes and sending fails with
# "No provider for smtp". Keep everything.
-keep class javax.mail.** { *; }
-keep class com.sun.mail.** { *; }
-keep class javax.activation.** { *; }
-keep class com.sun.activation.** { *; }
-keep class myjava.awt.datatransfer.** { *; }
-keep class org.apache.harmony.awt.** { *; }

# JavaMail mentions desktop-Java classes that do not exist on Android.
-dontwarn java.awt.**
-dontwarn java.beans.**
-dontwarn javax.security.**
-dontwarn javax.naming.**
-dontwarn org.apache.harmony.awt.**
-dontwarn myjava.awt.datatransfer.**

# --- OpenCV (sheet scanning) -----------------------------------------------
# The native library calls back into these classes by name (JNI).
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# --- Stack traces ------------------------------------------------------------
# Keeps line numbers so crash reports from the release build are readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile