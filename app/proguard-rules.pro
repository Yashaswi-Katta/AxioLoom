# ProGuard / R8 Release Hardening for AxioLoom (100% Offline)

-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn javax.management.**
-dontwarn java.beans.**
-dontwarn org.apfloat.**
-dontwarn org.slf4j.**
-dontwarn org.jgrapht.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.matheclipse.**
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn javax.imageio.**
-dontwarn org.hipparchus.**
-dontwarn ru.noties.jlatexmath.**
-dontwarn org.scilab.forge.jlatexmath.**
-dontwarn androidx.ink.**
-dontwarn ai.onnxruntime.**
-dontwarn com.google.common.**

# 1. Microsoft ONNX Runtime Mobile
-keep class ai.onnxruntime.** { *; }

# 2. Symja / MathEclipse Computer Algebra System & transitive reflection deps
-keep class org.matheclipse.** { *; }
-keep class org.apfloat.** { *; }
-keep class org.jgrapht.** { *; }

# 3. Hipparchus Math Library
-keep class org.hipparchus.** { *; }

# 4. JLatexMath Android Typesetting Engine
-keep class ru.noties.jlatexmath.** { *; }
-keep class org.scilab.forge.jlatexmath.** { *; }

# 5. AndroidX Ink & Motion Prediction
-keep class androidx.ink.** { *; }
-keep class androidx.input.motionprediction.** { *; }

# 6. Log4j
-keep class org.apache.logging.log4j.** { *; }

# 7. Kotlin metadata, generics, and AxioLoom AST/domain models
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keep class com.axioloom.app.domain.model.** { *; }
-keep class com.axioloom.app.ml.hmer.** { *; }
