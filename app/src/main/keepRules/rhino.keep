# NewPipeExtractor Rhino JS engine keep rules for R8 release builds.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
# Rhino 1.8.1 references desktop/JDK APIs absent on Android (JavaBeans, JSR-223, Dynalink).
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
