# Native code looks these up by name, which the shrinker can't see: renaming or removing one
# fails only in shrunk builds, when speech recognition starts. None of these libraries ships
# rules of its own. tools/ci/check_release.py checks the result.

# Vosk calls its library through JNA (issue #112), which reads Java classes from C.
-keep class com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
# JNA's desktop parts refer to AWT, which Android doesn't have.
-dontwarn java.awt.**

# sherpa-onnx reads its configuration fields and builds its results from C++ (issue #42).
-keep class com.k2fsa.sherpa.onnx.** { *; }

# ML Kit creates these by reflection when it starts. Its own rule keeps the classes but not their
# constructors, so translation could not start in shrunk builds (issue #44).
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# Failures are shown and reported by their exception's name (issue #46).
-keepnames class * extends java.lang.Throwable
