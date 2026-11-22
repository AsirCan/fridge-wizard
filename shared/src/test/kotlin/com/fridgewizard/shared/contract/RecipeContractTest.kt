package com.fridgewizard.shared.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * İstemci ile sunucunun birebir aynı olmak zorunda olduğu sözleşme (ADR-0006
 * Karar 3).
 *
 * [ValidationCode] adları tel üzerinde taşınır: istemci sunucudan gelen kodu
 * `name` ile eşleştirdiği için tek harflik sapma hatayı sessizce
 * `InvalidResponse`'a düşürür. Bu yüzden vokabüler burada **açıkça** sabitlenir;
 * bir kod eklenir/yeniden adlandırılırsa test düşer ve mock fikstürü ile
 * istemci eşlemesinin de güncellenmesi gerektiği hatırlatılır.
 */
class RecipeContractTest {

    @Test
    fun `dogrulama kodu vokabuleri sabittir`() {
        val expected = listOf(
            "EMPTY_INGREDIENTS",
            "TOO_MANY_INGREDIENTS",
            "INVALID_INGREDIENT_NAME",
            "SUSPICIOUS_INGREDIENT_NAME",
            "NEGATIVE_QUANTITY",
            "UNKNOWN_UNIT",
            "UNSUPPORTED_LANGUAGE",
            "INVALID_SERVINGS",
            "INVALID_MAX_TIME",
            "TOO_MANY_ALLERGENS",
            "INVALID_ALLERGEN",
            "INVALID_DIET_TAG",
            "INVALID_CUISINE",
            "MISSING_IMAGE",
            "INVALID_BASE64",
            "INVALID_IMPORT_URL",
            "NO_RECIPE_FOUND",
            "IMPORT_REFUSED_BY_SITE",
            "IMPORT_PAGE_NOT_FOUND",
            "IMPORT_SITE_ERROR",
            "INVALID_REPORT_REASON",
            "INVALID_REPORT_PAYLOAD",
        )

        assertEquals(expected, ValidationCode.entries.map { it.name })
    }

    @Test
    fun `bildirim nedeni vokabuleri ve sinirlari sabittir`() {
        assertEquals(
            listOf("HARMFUL", "WRONG_ALLERGEN", "INAPPROPRIATE", "INCORRECT", "OTHER"),
            ReportReason.entries.map { it.name },
        )
        assertEquals(500, ReportRequestLimits.MAX_COMMENT_LENGTH)
        assertEquals(10, ReportRequestLimits.MAX_REPORTS_PER_HOUR)
        assertEquals(90, ReportRequestLimits.RETENTION_DAYS)
    }

    @Test
    fun `kod adlari tel bicimiyle uyumlu buyuk harf snake_case`() {
        val wireFormat = Regex("[A-Z][A-Z0-9_]*")

        ValidationCode.entries.forEach { code ->
            assertTrue("tel üzerinde taşınamaz kod adı: ${code.name}", wireFormat.matches(code.name))
        }
    }

    @Test
    fun `sinir degerleri kontratta sabitlenmistir`() {
        assertEquals(50, RecipeRequestLimits.MAX_INGREDIENTS)
        assertEquals(80, RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH)
        assertEquals(10, RecipeRequestLimits.MAX_ALLERGENS)
        assertEquals(40, RecipeRequestLimits.MAX_PREFERENCE_LENGTH)
        assertEquals(1..12, RecipeRequestLimits.SERVINGS_RANGE)
        assertEquals(5..480, RecipeRequestLimits.MAX_TIME_RANGE)
    }

    @Test
    fun `araliklar bos degil ve alt sinir pozitif`() {
        listOf(RecipeRequestLimits.SERVINGS_RANGE, RecipeRequestLimits.MAX_TIME_RANGE).forEach { range ->
            assertTrue("aralık boş olamaz: $range", !range.isEmpty())
            assertTrue("alt sınır pozitif olmalı: $range", range.first > 0)
        }
    }
}
