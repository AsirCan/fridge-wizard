package com.fridgewizard.app.architecture

import com.fridgewizard.app.data.image.AndroidImageEncoder
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Veri Güvenliği beyanı ile gizlilik politikasının **aynı şeyi söylediğini**
 * denetler (issue #9 kapsam maddesi: *"Data Safety formu ile çapraz tutarlılık
 * kontrolü"*).
 *
 * `PrivacyPolicyClaimsTest` politikayı **koda** bağlar. Bu test üçüncü belgeyi
 * zincire ekler: `docs/data-safety.md`, Play formuna girilecek cevapları tutuyor
 * ve politikayla aynı olguları tekrar ediyor. Üç belge aynı gerçeği anlatıyorsa
 * biri değişip diğerleri kaldığında **hangisinin doğru olduğu belli olmaz** —
 * ve Play açısından form ile uygulamanın davranışı arasındaki her fark politika
 * ihlalidir.
 *
 * Zincir şöyle: kod → gizlilik politikası (TR + EN) → Veri Güvenliği cevapları.
 * Bir sabit değişirse `PrivacyPolicyClaimsTest`, bir cümle ayrışırsa bu test
 * kırmızıya döner.
 *
 * **Kapsamadığı şey:** formun Play Console'a doğru girildiğini doğrulayamaz.
 * Belge ile konsol arasındaki adım insanda; test yalnız belgenin doğru olmasını
 * garanti eder.
 */
class DataSafetyConsistencyTest {

    private val repoRoot = File("..")

    private val dataSafety: String by lazy { read("docs/data-safety.md") }
    private val policyTr: String by lazy { read("docs/gizlilik-politikasi.md") }
    private val policyEn: String by lazy { read("docs/privacy-policy.md") }

    @Test
    fun `veri guvenligi belgesi var ve bos degil`() {
        assertTrue(
            "docs/data-safety.md çok kısa; form cevapları eksik olabilir.",
            dataSafety.length > 2_000,
        )
    }

    /**
     * Görselin küçültüldüğü kenar üç belgede de aynı olmalı ve koddaki sabitle
     * eşleşmeli. Bu sayı Play formunda "fotoğraf toplanmıyor, işleniyor"
     * ayrımının dayanağı; belgeler ayrışırsa beyanın gerekçesi de ayrışır.
     */
    @Test
    fun `gorsel boyutu uc belgede de kodla ayni`() {
        val dimension = AndroidImageEncoder.MAX_DIMENSION_PX.toString()
        listOf(
            "docs/data-safety.md" to dataSafety,
            "docs/gizlilik-politikasi.md" to policyTr,
            "docs/privacy-policy.md" to policyEn,
        ).forEach { (path, text) ->
            assertTrue(
                "$path içinde görsel kenarı ($dimension px) geçmiyor. " +
                    "Kod sabiti değiştiyse üç belge birlikte güncellenmeli (issue #9, #8).",
                text.contains(dimension),
            )
        }
    }

    /**
     * "Tek izin CAMERA" cümlesi hem politikada hem formda var. Manifest'e yeni
     * bir izin eklendiğinde `PrivacyPolicyClaimsTest` zaten kırmızıya döner;
     * bu test o cümlenin **form belgesinden de** düşmediğini garanti eder.
     */
    @Test
    fun `kamera izni beyani her iki belgede de geciyor`() {
        assertTrue(
            "docs/data-safety.md CAMERA iznine değinmiyor; hassas izin beyanının " +
                "dayanağı belgesiz kalır.",
            dataSafety.contains("CAMERA"),
        )
        // Politika metni kullanıcıya yazılmış: izni sabit adıyla değil, çekimli
        // hâliyle anıyor ("tek izin **kameradır**"). Manifest sabitini arayan bir
        // denetim burada yanlış yere kırmızıya döner — kapının aradığı şey
        // cümlenin varlığı, yazım biçimi değil.
        assertTrue(
            "docs/gizlilik-politikasi.md kamera iznine değinmiyor.",
            policyTr.contains("kamera", ignoreCase = true),
        )
        assertTrue(
            "docs/privacy-policy.md kamera iznine değinmiyor.",
            policyEn.contains("camera", ignoreCase = true),
        )
    }

    /**
     * Form "veri toplanmıyor" diyor; bunun doğru kalması, izleme kütüphanesi
     * eklenmemesine bağlı. Aynı liste `PrivacyPolicyClaimsTest`'te derleme
     * dosyalarına karşı koşuyor — burada belgenin **iddiayı hâlâ taşıdığı**
     * denetleniyor. İkisi birlikte: iddia var mı, ve iddia doğru mu.
     */
    @Test
    fun `toplanmiyor beyani belgede duruyor`() {
        assertTrue(
            "docs/data-safety.md 'toplamıyor' özet cevabını içermiyor; " +
                "formun ana cevabı belgeden düşmüş olabilir.",
            dataSafety.contains("toplamıyor") || dataSafety.contains("toplanmıyor"),
        )
    }

    /**
     * Belgenin en kolay çürüyen kısmı, bugünkü cevabın **ne zaman
     * geçersizleşeceğini** söyleyen bölüm. O bölüm silinirse form ilk sürüm için
     * doğru kalır ama hesap/senkron/abonelik yayına girdiğinde kimse yeniden
     * doldurulması gerektiğini hatırlamaz — issue #8'e 15 Ağustos'ta düşülen
     * uyarının tamamı buydu.
     */
    @Test
    fun `gelecek degisiklik uyarisi belgede duruyor`() {
        listOf("#103", "#104", "#105", "#106").forEach { issue ->
            assertTrue(
                "docs/data-safety.md $issue'e değinmiyor. Bugünkü beyanın hangi işle " +
                    "geçersizleşeceği yazılı kalmalı.",
                dataSafety.contains(issue),
            )
        }
    }

    private fun read(path: String): String {
        val file = repoRoot.resolve(path)
        assertTrue("belge bulunamadı: ${file.absolutePath}", file.isFile)
        return file.readText()
    }
}
