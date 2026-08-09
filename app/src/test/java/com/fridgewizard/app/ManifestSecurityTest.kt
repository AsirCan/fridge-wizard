package com.fridgewizard.app

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ağ güvenliği duruşunun regresyon guard'ı (issue #7 kapsam maddesi 6).
 *
 * Cleartext'in release'te kapalı olması 17 Temmuz 2026'da kurulmuş bir
 * kazanım; tek bir manifest düzenlemesiyle sessizce kaybolabilir. Test bunu
 * metin düzeyinde sabitliyor — `BuildConfig` üzerinden bakmak mümkün değil,
 * çünkü unit testler yalnız debug varyantında koşuyor.
 */
class ManifestSecurityTest {

    private fun manifest(sourceSet: String): String {
        val file = File("src/$sourceSet/AndroidManifest.xml")
        assertTrue("manifest bulunamadı: ${file.absolutePath}", file.exists())
        return file.readText()
    }

    @Test
    fun `ana manifest cleartext trafigi kapatir`() {
        val main = manifest("main")

        assertTrue(
            "Ana manifest usesCleartextTraffic=\"false\" içermeli " +
                "(release ve staging bunu miras alır).",
            main.contains("""android:usesCleartextTraffic="false""""),
        )
        assertFalse(
            "Ana manifeste cleartext açan bir değer girmiş.",
            main.contains("""android:usesCleartextTraffic="true""""),
        )
    }

    /**
     * Debug overlay cleartext'i açar; bu bilinçlidir (QA mock backend
     * `http://localhost:8090`). Kritik olan `tools:replace` ile yalnız debug'a
     * sınırlı kalması — overlay başka bir source set'e taşınırsa release de
     * etkilenirdi.
     */
    @Test
    fun `cleartext yalniz debug overlay ile acilir`() {
        val debug = manifest("debug")

        assertTrue(
            "Debug overlay cleartext'i açmalı (QA mock backend http üzerinden).",
            debug.contains("""android:usesCleartextTraffic="true""""),
        )
        assertTrue(
            "Debug overlay tools:replace kullanmalı; aksi halde birleşme kuralı belirsizleşir.",
            debug.contains("""tools:replace="android:usesCleartextTraffic""""),
        )

        // Staging release'ten türüyor (ADR-0010) ve kendi overlay'i olmamalı.
        assertFalse(
            "Staging için cleartext overlay'i oluşturulmuş; staging üretim gibi davranmalı.",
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
        val allowed = setOf("https://api.invalid/", "http://localhost:8090/")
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
}
