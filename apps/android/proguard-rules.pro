# Mythen v1.0 R8 / ProGuard rules
# Preserves reflective SSH authentication/cipher classes, BouncyCastle Argon2id/Ed25519,
# and kotlinx.serialization descriptors for encrypted stores and portable archives.

# JSch SSH transport and custom UserAuthNone probe guard
-keep class com.jcraft.jsch.** { *; }
-keep class com.mythen.core.ssh.RequireCredential { *; }
-dontwarn com.jcraft.jsch.**
-dontwarn com.jcraft.jzlib.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.security.sasl.**
-dontwarn com.sun.jna.**
-dontwarn org.newsclub.net.unix.**

# BouncyCastle cryptographic provider (Argon2id v19 backup KDF, Ed25519, SSH KEX/MAC)
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# kotlinx.serialization generated serializers, companions, and @Serializable models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.mythen.**$$serializer { *; }
-keepclassmembers class com.mythen.** {
    *** Companion;
}
-keepclasseswithmembers class com.mythen.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.mythen.** { *; }
-keep class com.mythen.**$Companion { *; }
