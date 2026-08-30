package com.fridgewizard.app.architecture

import com.fridgewizard.app.data.image.AndroidImageEncoder
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gizlilik politikasının **kodla uyumlu kaldığını** denetler (issue #9).
 *
 * Politika bir pazarlama metni değil, davranış taahhüdüdür: *"görsel yalnız
 * işlem süresince bellekte"*, *"geçmişte en fazla 20 kayıt"*, *"reklam yok,
 * analitik yok"* gibi cümleler ölçülebilir iddialardır. Kod değişip metin
 * değişmezse politika sessizce yalan söylemeye başlar — ve bu, Play'in Veri
 * Güvenliği beyanıyla da çelişir.
 *
 * Issue #9'un *"backend loglama/analitik eklendikçe politikanın güncel tutulma
 * süreci"* maddesinin teknik karşılığı budur: süreç bir hatırlatma değil, bir
 * kapıdır.
 *
 * Denetlenen yalnız makine-doğrulanabilir iddialar. "Fotoğraf saklanmıyor" gibi
 * cümleler kod okumasıyla doğrulanır ve buraya sığmaz; onlar politika
 * güncellenirken elle gözden geçirilir.
 */
class PrivacyPolicyClaimsTest {

    private val repoRoot = File("..")

    private val policies: List<Pair<String, String>> by lazy {
        listOf("docs/gizlilik-politikasi.md", "docs/privacy-policy.md").map { path ->
            val file = repoRoot.resolve(path)
            assertTrue("gizlilik politikası bulunamadı: ${file.absolutePath}", file.isFile)
            path to file.readText()
        }
    }

    @Test
    fun `iki dilde de politika var ve bos degil`() {
        policies.forEach { (path, text) ->
            assertTrue("$path çok kısa; metin eksik olabilir", text.length > 2_000)
        }
    }

    /**
     * Politikadaki sayılar koddaki sabitlerle aynı olmalı. Sabit değişip metin
     * değişmezse kullanıcıya yanlış bir taahhüt verilmiş olur.
     */
    @Test
    fun `politikadaki sayilar koddaki sabitlerle ayni`() {
        val claims = mapOf(
            "geçmiş kayıt sınırı" to RecipeHistoryRepository.MAX_ENTRIES.toString(),
            "görsel en uzun kenar" to AndroidImageEncoder.MAX_DIMENSION_PX.toString(),
            // Bu sabit private bir companion'da; görünürlüğünü yalnız test
            // görsün diye gevşetmek, üretim API'sini teste göre şekillendirmek
            // olurdu. Kaynaktan okumak aynı bağı kuruyor.
            "oturum içi tanıma önbelleği" to constantFromSource(
                "app/src/main/java/com/fridgewizard/app/data/repository/" +
                    "RemoteIngredientRecognitionRepository.kt",
                "DEFAULT_MAX_CACHED_IMAGES",
            ),
        )

        policies.forEach { (path, text) ->
            claims.forEach { (label, value) ->
                assertTrue(
                    "$path içinde '$label' için $value geçmiyor. Kod sabiti değiştiyse " +
                        "politika metni de güncellenmeli (issue #9).",
                    text.contains(value),
                )
            }
        }
    }

    /**
     * Politika "reklam yok, analitik yok, çökme izleme yok" diyor. Bir gün
     * eklenirse (issue #12) bu test kırmızıya döner ve politikanın önce
     * güncellenmesi gerektiğini hatırlatır.
     */
    @Test
    fun `analitik reklam veya cokme izleme bagimliligi yok`() {
        val buildFile = repoRoot.resolve("app/build.gradle.kts")
        assertTrue("app/build.gradle.kts bulunamadı", buildFile.isFile)
        val text = buildFile.readText().lowercase()

        val found = TRACKING_LIBRARIES.filter { text.contains(it) }

        assertTrue(
            "Politika 'reklam yok, analitik yok, çökme izleme yok' diyor ama şu " +
                "bağımlılıklar bulundu: $found.\nÖnce gizlilik politikası ve Play Veri " +
                "Güvenliği formu güncellenmeli (issue #9, #12, #8), sonra bu liste.",
            found.isEmpty(),
        )
    }

    /**
     * Politika "uygulamanın kendi talep ettiği tek izin kameradır" diyor.
     * Manifest'e yeni bir izin eklenirse metin de değişmeli.
     */
    @Test
    fun `uygulamanin kendi beyan ettigi tek izin kamera`() {
        val manifest = repoRoot.resolve("app/src/main/AndroidManifest.xml")
        assertTrue("manifest bulunamadı", manifest.isFile)

        val declared = PERMISSION.findAll(manifest.readText())
            .map { it.groupValues[1] }
            .toList()

        assertTrue(
            "Uygulamanın beyan ettiği izinler: $declared. Politika yalnız CAMERA " +
                "diyor; yeni izin eklendiyse metin de güncellenmeli (issue #9).",
            declared == listOf("android.permission.CAMERA"),
        )
    }

    /** Kaynaktaki `const val <ad> = <sayı>` değerini okur. */
    private fun constantFromSource(path: String, name: String): String {
        val file = repoRoot.resolve(path)
        assertTrue("kaynak bulunamadı: ${file.absolutePath}", file.isFile)
        val match = Regex("""const val $name = (\d+)""").find(file.readText())
        assertTrue("$name sabiti $path içinde bulunamadı", match != null)
        return match!!.groupValues[1]
    }

    private companion object {
        val PERMISSION = Regex("""<uses-permission android:name="([^"]+)"""")

        /** Adı geçtiğinde politikanın yalanlanacağı kütüphaneler. */
        val TRACKING_LIBRARIES = listOf(
            "crashlytics",
            "firebase-analytics",
            "sentry",
            "bugsnag",
            "play-services-ads",
            "appsflyer",
            "amplitude",
            "mixpanel",
        )
    }
}
