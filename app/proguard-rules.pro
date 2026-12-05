# R8 rules of the app itself. Libraries bring their own (Compose, Media3, Koin, kotlinx.serialization,
# Navigation 3); :core:ffmpeg brings its JNI rules as consumer rules. Full mode, with optimisation, is on.

# Crash reports stay readable: line numbers kept, the file name a constant. The mapping file
# (build/outputs/mapping/release/mapping.txt) turns names back.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Verbose, debug and info logging go from the release; warnings and errors stay, as they are what a
# user's logcat is asked for.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
