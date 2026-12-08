# NewPipeExtractor Rhino JS engine keep rules for R8 release builds.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
