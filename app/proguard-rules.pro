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
