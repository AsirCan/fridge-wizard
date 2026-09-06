package com.fridgewizard.app

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ağ güvenliği duruşunun regresyon guard'ı (issue #7 kapsam maddesi 6,
 * issue #37).
 *
 * Cleartext'in release'te kapalı olması 17 Temmuz 2026'da kurulmuş bir
 * kazanım; tek bir manifest düzenlemesiyle sessizce kaybolabilir. Test bunu
 * metin düzeyinde sabitliyor — `BuildConfig` üzerinden bakmak mümkün değil,
 * çünkü unit testler yalnız debug varyantında koşuyor.
 *
 * 12 Ağustos 2026'da politika `usesCleartextTraffic` niteliğinden ağ güvenliği
 * yapılandırmasına taşındı (ADR-0016). Politikanın **içeriği**
 * [com.fridgewizard.app.security.NetworkSecurityConfigTest] içinde denetlenir;
 * burada denetlenen şey manifest bağlantısının yerinde durmasıdır.
 */
class ManifestSecurityTest {

    private fun manifest(sourceSet: String): String {
        val file = File("src/$sourceSet/AndroidManifest.xml")
        assertTrue("manifest bulunamadı: ${file.absolutePath}", file.exists())
        return file.readText()
    }

    /**
     * Bağlantı koparsa uygulama sessizce platform varsayılanlarına döner:
     * pin-set uygulanmaz ve cleartext yasağı yalnız API 28+ varsayılanına
     * kalır. Kayıp derleme hatası üretmediği için kapı buraya konuldu.
     */
    @Test
    fun `ana manifest ag guvenlik yapilandirmasini baglar`() {
        val main = manifest("main")

        assertTrue(
            "Ana manifest android:networkSecurityConfig=\"@xml/network_security_config\" içermeli " +
                "(cleartext yasağı ve üretim pin-set'i orada — ADR-0016).",
            main.contains("""android:networkSecurityConfig="@xml/network_security_config""""),
        )
    }

    /**
     * `usesCleartextTraffic` niteliği geri gelmemeli: ağ güvenliği
     * yapılandırması varken platform onu **yok sayar**. Manifest'te durması
     * iki doğruluk kaynağı üretir ve okuyana yanlış güvence verir — özellikle
     * `"false"` yazan bir nitelik, NSC'de cleartext açılmışken de orada durur.
     */
    @Test
    fun `manifestte cleartext niteligi kalmadi`() {
        listOf("main", "debug", "staging").forEach { sourceSet ->
            val file = File("src/$sourceSet/AndroidManifest.xml")
            if (!file.exists()) return@forEach

            assertFalse(
                "$sourceSet manifestinde usesCleartextTraffic kalmış; politika " +
                    "network_security_config.xml'de tutuluyor (ADR-0016).",
                file.readText().contains("android:usesCleartextTraffic"),
            )
        }
    }

    /** Staging release'ten türüyor (ADR-0010) ve kendi overlay'i olmamalı. */
    @Test
    fun `staging kendi manifest overlayini tasimaz`() {
        assertFalse(
            "Staging için manifest overlay'i oluşturulmuş; staging üretim gibi davranmalı.",
            File("src/staging/AndroidManifest.xml").exists(),
        )
    }

    /**
     * Adresler kaynak kodda tutulmaz (ADR-0010): `local.properties` ya da
     * ortam değişkeninden gelir. Sabit bir üretim/staging adresi commit
     * edilirse issue #7'nin kabul ölçütü ("Release APK içinde staging URL'si
     * bulunmaz") sessizce ihlal edilir.
     */
    @Test
    fun `build dosyasinda sabit ortam adresi yok`() {
        val buildFile = File("build.gradle.kts").readText()

        // Yer tutucu ve yerel geliştirme adresleri beklenen istisnalardır.
        //
        // `.invalid` bilinçli: IANA'nın hiçbir zaman çözünmeyeceğini garanti
        // ettiği TLD. Yer tutucu bir adres yanlışlıkla kullanılırsa istek
        // çözünürlük aşamasında düşer, rastgele bir siteye gitmez — listeye
        // girme koşulu da bu. Gerçek bir adres buraya **eklenmez**;
        // `local.properties` ya da ortam değişkeninden okunur (ADR-0010).
        val allowed = setOf(
            "https://api.invalid/",
            // Gizlilik politikası adresi henüz yok (issue #9); gelene kadar
            // ayarlardaki bağlantı satırı hiç çizilmiyor.
            "https://privacy.invalid/",
            "http://localhost:8090/",
        )
        // Kaynak dosyada adresi izleyen kaçış (`\"`), backtick ve parantez
        // eşleşmeye dahil olmamalı; aksi halde izinli liste tutmaz.
        val urls = Regex("""https?://[^"\s)\\`]+""").findAll(buildFile)
            .map { it.value }
            .filterNot { it in allowed }
            // Yorumlardaki belge bağlantıları adres yapılandırması değildir.
            .filterNot { it.startsWith("https://developer.android.com") }
            .filterNot { it.startsWith("https://github.com") }
            .toList()

        assertTrue(
            "build.gradle.kts içinde sabit ortam adresi bulundu: $urls\n" +
                "Adresler local.properties ya da ortam değişkeninden okunmalı (ADR-0010).",
            urls.isEmpty(),
        )
    }

    /**
     * Pinler de adresler gibi build girdisidir (ADR-0016 Karar 2). Depoya
     * yazılmış bir pin, rotasyonu kod değişikliğine bağlar: acil bir sertifika
     * değişiminde düzeltme mağaza güncellemesi hızında gelir.
     */
    @Test
    fun `pinler kaynak dosyalarda sabitlenmemis`() {
        val pinLiteral = Regex("""sha256/[A-Za-z0-9+/]{43}=""")
        val sources = listOf(File("build.gradle.kts"), File("src/main/AndroidManifest.xml"))

        sources.forEach { file ->
            val hits = pinLiteral.findAll(file.readText()).map { it.value }.toList()
            assertTrue(
                "${file.name} içinde sabit pin bulundu: $hits\n" +
                    "Pinler `api.pins.<env>` / API_PINS_<ENV> ile verilir (docs/pin-rotasyon-runbook.md).",
                hits.isEmpty(),
            )
        }
    }
}
