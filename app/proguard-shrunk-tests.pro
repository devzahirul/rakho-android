# The test APK for the "shrunk" build: nothing removed, only pointed at the app's new names.
-dontshrink
-dontoptimize
-dontwarn **
-keep class app.rakho.** { *; }
-keep class androidx.test.** { *; }
-keep class org.junit.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
