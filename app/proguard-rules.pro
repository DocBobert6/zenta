# Zenta Build 3: InnerTubeX, Ktor and kotlinx.serialization resolve
# serializers and engines reflectively; keep their public surface.
-dontwarn org.robolectric.**
-dontwarn io.ktor.**
-dontwarn kotlinx.serialization.**
-keep class com.metrolist.innertubex.** { *; }
-keep class meow.nyx.quackjs.** { *; }
-keep class io.ktor.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
