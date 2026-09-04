# Buzdolabı Sihirbazı — release R8 kuralları (ROADMAP 13.7.3).
# Retrofit 3, OkHttp 5, Room 2.8, Hilt 2.60 ve Compose kendi consumer
# kurallarını taşır; burada yalnız projeye özgü ihtiyaçlar tutulur.

# Crash raporlarında okunabilir satır numaraları (dosya adları gizlenir).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# kotlinx.serialization: @Serializable DTO'ların üretilmiş serializer'ları
# yansımayla bulunur; alan adları API kontratının kendisidir.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers @kotlinx.serialization.Serializable class com.fridgewizard.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.fridgewizard.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.fridgewizard.app.**$$serializer { *; }

# Retrofit suspend fonksiyonlarının generic imzaları çalışma zamanında okunur.
-keepattributes Signature, InnerClasses, EnclosingMethod, Exceptions

# Credential Manager (issue #103) için elle kural **eklenmedi** — ölçüldü:
# `credentials-play-services-auth:1.6.0` sağlayıcı keep kuralını consumer rule
# olarak kendisi taşıyor, `credentials:1.6.0` ise "intentionally empty …safe to
# shrink" diyor (release `configuration.txt`, 4 Eyl 2026). Google rehberlerinde
# dolaşan `-keep class androidx.credentials.playservices.**` satırı bu sürümde
# yalnızca kopyadır; eklemek R8'e yalan söylemek ve gereksiz sınıf tutmak olurdu.
