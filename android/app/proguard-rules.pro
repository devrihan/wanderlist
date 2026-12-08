# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.devrihan.wanderlist.**$$serializer { *; }
-keepclassmembers class com.devrihan.wanderlist.** { *** Companion; }
-keepclasseswithmembers class com.devrihan.wanderlist.** { kotlinx.serialization.KSerializer serializer(...); }

# Ktor / Supabase
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-keep class io.ktor.** { *; }
-keep class io.github.jan.supabase.** { *; }
-dontwarn java.lang.management.**

# osmdroid
-dontwarn org.osmdroid.**

# Credential Manager
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
