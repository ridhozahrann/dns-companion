# SPDX-License-Identifier: GPL-3.0-only

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.dnscompanion.app.**$$serializer { *; }
-keepclassmembers class org.dnscompanion.app.** {
    *** Companion;
}
-keepclasseswithmembers class org.dnscompanion.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp / Okio optional platform dependencies
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
