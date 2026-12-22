# Added to the release rules in the "shrunk" build, which only device tests use: what the tests
# call must still be there. Never add a rule for a library the app uses from native code or by
# reflection (ML Kit, Vosk, sherpa-onnx): that would hide the faults this build exists to find.
-keep class app.rakho.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
# Used by the test runner, and left out of the test APK because the app has them.
-keep class androidx.tracing.** { *; }
-keep class androidx.concurrent.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.annotation.** { *; }
-keep class androidx.core.** { *; }
-keep class com.google.common.util.concurrent.** { *; }
