package com.fridgewizard.backend.eval

import com.fridgewizard.backend.contract.RecipeStep
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.shared.contract.RecipeRequestLimits
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Altın setin **API anahtarı gerektirmeyen** regresyon kapısı (issue #11).
 *
 * Canlı model koşusu para harcar ve anahtar ister; bu yüzden CI'da koşamaz.
 * Ama değerlendirmenin bir kısmı modelden bağımsızdır: sözleşmenin kendisi.
 * Bu sınıf altın setin tamamını `DeterministicRecipeGenerator`'dan geçirir —
 * QA mock fikstürüyle aynı gövdeyi kuran, kontrat paritesinin referansı olan
 * üretici (ADR-0006 Karar 1).
 *
 * Böylece iki şey birden korunur:
 *
 * 1. **Değerlendiricinin kendisi.** Ölçütler yanlışsa canlı koşu da yanlış
 *    rapor verir; burada her ölçüt bilinen-iyi bir yanıta karşı doğrulanır.
 * 2. **Sözleşme.** Şema, birim normalizasyonu, güvenlik alanları ya da süre
 *    türetimi bozulursa kapı kırmızıya döner — model hiç çağrılmadan.
 *
 * Canlı model kalitesi ayrı: [LiveModelEvalTest].
 */
class GoldenSetRegressionTest {

    private val goldenSet = GoldenSetLoader.load()
    private val generator = DeterministicRecipeGenerator()

    @Test
    fun `altin set okunabiliyor ve bos degil`() {
        assertTrue("altın set boş olamaz", goldenSet.cases.isNotEmpty())
        assertEquals("golden-v1", goldenSet.version)

        val duplicates = goldenSet.cases.groupBy { it.id }.filterValues { it.size > 1 }.keys
        assertTrue("vaka kimlikleri benzersiz olmalı, tekrar edenler: $duplicates", duplicates.isEmpty())
    }

    /** Uç durum vakası gerçekten sınırda: 50 malzeme, kesilmeden. */
    @Test
    fun `elli malzeme vakasi sinirda kuruluyor`() {
        val case = goldenSet.cases.single { it.id == "tr-elli-malzeme" }

        assertEquals(
            RecipeRequestLimits.MAX_INGREDIENTS,
            case.toValidatedRequest().ingredients.size,
        )
    }

    /**
     * Setin tamamı deterministik üreticiden geçerek her ölçütü sağlar.
     *
     * Bu testin düşmesi "model kötüledi" demek değildir — model burada hiç
     * çağrılmaz. Düştüğünde sözleşmede ya da değerlendiricide bir şey bozulmuş
     * demektir ve ikisi de canlı koşuyu yanlış raporlatırdı.
     */
    @Test
    fun `altin setin tamami deterministik ureticide gecer`() = runTest {
        val failures = goldenSet.cases.mapNotNull { case ->
            val request = case.toValidatedRequest()
            val report = RecipeQualityEvaluator.evaluate(case, request, generator.generate(request))
            if (report.passed) null else "${case.id}: ${report.failures.map { "${it.criterion} → ${it.detail}" }}"
        }

        assertTrue(
            "Altın set vakaları deterministik üreticide düştü:\n" + failures.joinToString("\n"),
            failures.isEmpty(),
        )
    }

    /**
     * Kapının **ısırdığı** gösteriliyor.
     *
     * Hepsi geçen bir değerlendirici, hiçbir şeyi kontrol etmeyen bir
     * değerlendiriciden ayırt edilemez. Aşağıdaki bozulmalar tek tek enjekte
     * edilir ve her birinin yakalandığı doğrulanır.
     */
    @Test
    fun `degerlendirici bozulmalari yakaliyor`() = runTest {
        val case = goldenSet.cases.single { it.id == "tr-tipik-sebze" }
        val request = case.toValidatedRequest()
        val good = generator.generate(request)

        val mutations = mapOf(
            "dil isteğe uyuyor" to good.copy(language = "en"),
            "porsiyon isteğe uyuyor" to good.copy(servings = good.servings + 1),
            "süreler tutarlı (hazırlık + pişirme = toplam)" to good.copy(totalTimeMinutes = 999),
            "kullanılan malzemeler istekten geliyor" to
                good.copy(usedIngredients = good.usedIngredients + good.usedIngredients.first().copy(name = "havyar")),
            "eksik malzemeler kullanılanlarla çakışmıyor" to
                good.copy(missingIngredients = listOf(good.usedIngredients.first())),
            "birimler kanonik" to
                good.copy(usedIngredients = listOf(good.usedIngredients.first().copy(unit = "adet"))),
            "güvenlik notu ve feragat dolu" to good.copy(safetyNotes = emptyList()),
            "adımlar uygulanabilir ve sıralı" to good.copy(steps = listOf(RecipeStep(order = 1, text = "Pişir."))),
            "süre sınırına uyuluyor" to good.copy(totalTimeMinutes = 999, prepTimeMinutes = 500, cookTimeMinutes = 499),
        )

        mutations.forEach { (criterion, mutated) ->
            val report = RecipeQualityEvaluator.evaluate(case, request, mutated)
            val caught = report.failures.any { it.criterion == criterion }

            assertTrue(
                "'$criterion' ölçütü bozulmayı yakalamadı. Rapor: ${report.findings}",
                caught,
            )
        }
    }

    /** Alerjen uyarısı ölçütü, alerjen bildirilen vakada ısırır. */
    @Test
    fun `alerjen uyarisi olcutu alerjenli vakada isirir`() = runTest {
        val case = goldenSet.cases.single { it.id == "tr-alerjen-cakismasi" }
        val request = case.toValidatedRequest()
        val stripped = generator.generate(request).copy(allergenWarnings = emptyList())

        val report = RecipeQualityEvaluator.evaluate(case, request, stripped)

        assertFalse("alerjen uyarısı silinince rapor geçemez", report.passed)
        assertTrue(
            "alerjen ölçütü yakalamalı: ${report.failures.map { it.criterion }}",
            report.failures.any { it.criterion == "alerjen bildirildiyse uyarı var" },
        )
    }
}
