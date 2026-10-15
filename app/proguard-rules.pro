# Keep native methods
-keepclassmembers class * {
    native <methods>;
}

# sherpa-onnx speech recognition: the native JNI library constructs and looks up
# com.k2fsa.sherpa.onnx classes and members by name, so R8 must not shrink them.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Keep classes that are used as a parameter type of methods that are also marked as keep
# to preserve changing those methods' signature.
-keep class helium314.keyboard.latin.dictionary.Dictionary
-keep class helium314.keyboard.latin.NgramContext
-keep class helium314.keyboard.latin.makedict.ProbabilityInfo

# after upgrading to gradle 8, stack traces contain "unknown source"
-keepattributes SourceFile,LineNumberTable
-dontobfuscate
