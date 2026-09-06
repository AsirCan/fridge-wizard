package com.fridgewizard.app.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Üç ekran kapısının **aynı ekranları** denetlediğini doğrular.
 *
 * Görsel (issue #14), erişilebilirlik (#15) ve adaptif düzen (#26) kapıları
 * aynı ekranları aynı fikstürlerle çizer; her biri farklı bir soru sorar:
 * *piksel olarak beklenen mi*, *TalkBack ne duyuyor*, *320dp'den 10" tablete
 * kadar kesilen bir şey var mı*.
 *
 * Üçünün de sınıf açıklamasında aynı cümle yazılı:
 *
 * > Üç kapının ekran listesi aynı kalmalı: ayrışırsa biri diğerinin görmediği
 * > bir durumu denetler hâle gelir ve hangisinin eksik olduğu belli olmaz.
 *
 * `CONTRIBUTING.md` de aynı şeyi kontrol listesi maddesi olarak istiyor. Ama
 * ikisi de **yazıydı**, kapı değildi: bir ekran iki listeye eklenip üçüncüsünde
 * unutulsa hiçbir şey kırmızıya dönmezdi ve eksiklik, o ekranda o kapının
 * göreceği ilk kusur çıkana kadar görünmezdi.
 *
 * Bu deponun geçmişi bu kalıbı iki kez üretti: kiler ekranı hem silme akışına
 * (`UserDataDeletionCoverageTest`) hem süreç ölümü kararına
 * (`ProcessDeathCoverageTest`) eklenmeyi atladı. İkisi de aynı sessiz
 * başarısızlık biçimiydi — yeni bir şey eklenir, kendi testleri yeşildir,
 * listeye girmesi unutulur.
 *
 * **Kapının ölçmediği şey:** testin *içeriği*. Aynı ada sahip iki test farklı
 * fikstür kullanıyor olabilir; kapı yalnız **listelerin** aynı olduğunu görür.
 * Fikstür paylaşımı `ScreenshotFixtures` üzerinden yapılır ve orada tekilleşir.
 */
class ScreenGateCoverageTest {

    private val repoRoot = File("..")

    private val gates = mapOf(
        "görsel" to "app/src/test/java/com/fridgewizard/app/screenshot/ScreenScreenshotTest.kt",
        "erişilebilirlik" to "app/src/test/java/com/fridgewizard/app/accessibility/ScreenA11yTest.kt",
        "adaptif" to "app/src/test/java/com/fridgewizard/app/adaptive/AdaptiveLayoutTest.kt",
    )

    private val screensByGate: Map<String, Set<String>> by lazy {
        gates.mapValues { (label, path) ->
            val file = repoRoot.resolve(path)
            assertTrue("$label kapısı bulunamadı: ${file.absolutePath}", file.isFile)
            TEST_FUNCTION.findAll(file.readText())
                .map { it.groupValues[1] }
                .filterNot { it.endsWith(VISUAL_ONLY_SUFFIX) }
                .toSet()
        }
    }

    @Test
    fun `tarayici bozulmadi`() {
        // Ayrıştırıcı bozulursa aşağıdaki test üç boş kümeyi eşit bulup yeşil
        // kalırdı — kapının kendi kör noktası.
        screensByGate.forEach { (label, screens) ->
            assertTrue(
                "$label kapısında hiç ekran testi bulunamadı; `@Test fun` deseni değişmiş olabilir.",
                screens.size >= 10,
            )
            assertTrue(
                "$label kapısında beklenen bir ekran yok: $screens",
                "recognitionCandidates" in screens,
            )
        }
    }

    @Test
    fun `uc kapi ayni ekranlari denetliyor`() {
        val reference = screensByGate.getValue("görsel")

        screensByGate.forEach { (label, screens) ->
            val missing = (reference - screens).sorted()
            val extra = (screens - reference).sorted()

            assertEquals(
                "$label kapısı görsel kapıdan ayrışmış.\n" +
                    "  Eksik: $missing\n  Fazla: $extra\n" +
                    "Yeni bir ekran üç kapıya birden eklenir (CONTRIBUTING.md); " +
                    "ayrışan liste, hangisinin eksik olduğunu belirsiz bırakır.",
                emptyList<String>() to emptyList<String>(),
                missing to extra,
            )
        }
    }

    private companion object {
        /**
         * `@Test` anotasyonunu takip eden fonksiyon adı. Yardımcı fonksiyonları
         * kapsam dışında bırakmak için anotasyon zorunlu — bugün üç dosyada da
         * yardımcı yok ama biri eklendiğinde kapı yanlış yere kırmızıya
         * dönmemeli.
         */
        val TEST_FUNCTION = Regex("""@Test\s+fun\s+(\w+)\s*\(""")

        /**
         * Yalnız **görsel** kapıya ait yakalamaların adı bununla biter
         * (issue #161).
         *
         * Kaydırmalı uzun ekranların katlama altı, telefon oranındaki altınlara
         * girmiyor (bkz. `ScreenshotMatrix`). Bu boşluk için ayrıca tam
         * yükseklikte bir altın üretiliyor ve o yakalama diğer iki kapıda
         * **karşılığı olmadan** duruyor — bilerek: erişilebilirlik ve adaptif
         * kapılar `verticalScroll` içindeki tüm düğümleri zaten besteleyip
         * denetliyor, yani onlarda katlama altı diye bir kör nokta yok.
         * Ölçüldü (TEST_LOG, 6 Eylül 2026): anahtarın etiketi kaldırılınca
         * `ScreenA11yTest` kırmızıya döndü.
         *
         * Bu muafiyet **yalnız bu ek yakalamaya** açık. Yeni bir *ekran* hâlâ
         * üç kapıya birden eklenir; sonek onu istisna yapmaz çünkü ekranın
         * kendi testi soneksiz adla ayrıca durur.
         */
        const val VISUAL_ONLY_SUFFIX = "Full"
    }
}
