package com.fridgewizard.app.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Toolchain sürümlerinin **üç yerde birden** aynı kaldığını denetler.
 *
 * Sürüm gerçeği `gradle/libs.versions.toml`'dadır. İki kopyası daha var ve
 * ikisi de Dependabot'un göremediği yerlerde:
 *
 * | Kopya | Neden ayrışır |
 * |---|---|
 * | `gradle/wrapper/gradle-wrapper.properties` | Dependabot **yalnız** bu dosyayı günceller; TOML'daki bilgi satırını değil |
 * | `TEST_LOG.md` → "Ortam ve Sabitlenen Sürümler" | Dependabot bu tabloyu hiç bilmez |
 *
 * `CLAUDE.md` ikisini de yazıyor — *"TOML'daki bilgi satırı elle eşitlenmezse
 * belgeler yalan söyler"* ve *"Dependabot bu tabloyu bilmez; her toolchain
 * bump'ında elle güncellenir"* — ama **kural olarak, kapı olarak değil.**
 *
 * Ve kural fiilen atlandı: AGP 9.3.1 → 9.3.2 bump'ında (PR #123) TEST_LOG
 * tablosu 9.3.1'de kaldı ve elle düzeltildi (3 Eylül 2026). Bir sonraki
 * bump'ta aynı şeyin olmaması için hatırlamaya değil kapıya bağlandı.
 *
 * **Neden bu kadar önemli:** bu tablo, deponun hangi sürümlerle çalıştığını
 * söyleyen tek yer. Yanlış olduğunda kimse fark etmez — çünkü derleme yine
 * geçer. Yalnız belgeyi okuyan yanılır.
 */
class ToolchainVersionConsistencyTest {

    private val repoRoot = File("..")

    private val catalog: String by lazy { read("gradle/libs.versions.toml") }
    private val wrapper: String by lazy { read("gradle/wrapper/gradle-wrapper.properties") }
    private val testLog: String by lazy { read("TEST_LOG.md") }

    /**
     * Wrapper'ın indirdiği Gradle sürümü ile katalogdaki bilgi satırı aynı
     * olmalı. Dependabot wrapper'ı günceller, TOML'u güncellemez.
     */
    @Test
    fun `gradle surumu wrapper ile katalogda ayni`() {
        val fromWrapper = Regex("""gradle-([\d.]+)-(?:bin|all)\.zip""")
            .find(wrapper)
            ?.groupValues
            ?.get(1)
        assertTrue("wrapper distributionUrl okunamadı", fromWrapper != null)

        assertEquals(
            "gradle-wrapper.properties $fromWrapper diyor, libs.versions.toml " +
                "${catalogVersion("gradle")}. Dependabot yalnız wrapper'ı günceller; " +
                "TOML'daki bilgi satırı elle eşitlenir (CLAUDE.md).",
            fromWrapper,
            catalogVersion("gradle"),
        )
    }

    /**
     * `TEST_LOG.md`'nin sürüm tablosu katalogla eşleşmeli.
     *
     * Yalnız katalogdan **türetilebilen** satırlar denetlenir. JDK, SDK
     * seviyeleri ve Redis imajı gibi satırların kaynağı başka yerlerde; onları
     * buradan doğrulamak yanlış bir kesinlik verirdi.
     */
    @Test
    fun `TEST_LOG surum tablosu katalogla ayni`() {
        val rows = mapOf(
            "Android Gradle Plugin" to "agp",
            "Gradle Wrapper" to "gradle",
            "Kotlin / Compose Compiler" to "kotlin",
            "KSP" to "ksp",
            "Compose BOM" to "composeBom",
        )

        val drifted = rows.mapNotNull { (label, key) ->
            val documented = testLogVersion(label)
            val actual = catalogVersion(key)
            if (documented == actual) null else "$label: TEST_LOG=$documented, katalog=$actual"
        }

        assertEquals(
            "TEST_LOG'un sürüm tablosu katalogdan ayrışmış:\n" + drifted.joinToString("\n") +
                "\nTablo elle eşitlenir — Dependabot onu bilmez (docs/ci-cd.md § Dependabot prosedürü).",
            emptyList<String>(),
            drifted,
        )
    }

    /**
     * Ayrıştırıcılar bozulursa yukarıdaki testler "her ikisi de null" diyerek
     * yeşil kalırdı. Kapının kendi zemini ayrıca denetlenir.
     */
    @Test
    fun `ayristiricilar calisiyor`() {
        listOf("agp", "gradle", "kotlin", "ksp", "composeBom").forEach { key ->
            assertTrue(
                "katalogdan '$key' okunamadı; TOML biçimi değişmiş olabilir",
                catalogVersion(key)?.firstOrNull()?.isDigit() == true,
            )
        }
        listOf("Android Gradle Plugin", "Gradle Wrapper", "Kotlin / Compose Compiler").forEach { label ->
            assertTrue(
                "TEST_LOG tablosundan '$label' satırı okunamadı; tablo biçimi değişmiş olabilir",
                testLogVersion(label)?.firstOrNull()?.isDigit() == true,
            )
        }
    }

    /** `[versions]` bloğundaki `anahtar = "değer"` satırı. */
    private fun catalogVersion(key: String): String? =
        Regex("""^$key\s*=\s*"([^"]+)"""", RegexOption.MULTILINE).find(catalog)?.groupValues?.get(1)

    /**
     * `| <etiket> | <sürüm> … |` satırının ikinci hücresindeki sürüm.
     *
     * Hücrede sürümden sonra açıklama olabiliyor ("9.3.2 — IDE sync için…");
     * yalnız baştaki sürüm belirteci alınır.
     */
    private fun testLogVersion(label: String): String? =
        Regex("""^\|\s*${Regex.escape(label)}\s*\|\s*([\d][\w.\-]*)""", RegexOption.MULTILINE)
            .find(testLog)
            ?.groupValues
            ?.get(1)

    private fun read(path: String): String {
        val file = repoRoot.resolve(path)
        assertTrue("dosya bulunamadı: ${file.absolutePath}", file.isFile)
        return file.readText()
    }
}
