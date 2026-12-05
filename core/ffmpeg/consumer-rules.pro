# Shipped with :core:ffmpeg to whatever app uses it, so its JNI keeps working in a minified build.
# The native side binds its functions by name (Java_<package>_<class>_<method>): the classes with
# native methods, and those methods, keep their names.
-keepclasseswithmembernames,includedescriptorclasses class com.onthecrow.projectcologne.core.ffmpeg.** {
    native <methods>;
}
