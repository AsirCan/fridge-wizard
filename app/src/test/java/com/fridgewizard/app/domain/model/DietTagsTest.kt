package com.fridgewizard.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DietTags] veri yapısı invariantları: mükerrer olmaması, POPULAR ⊆ ALL,
 * CATEGORIZED'ın ALL'u tam kapsaması.
 */
class DietTagsTest {

    @Test
    fun `ALL has no duplicates`() {
        assertEquals(
            "ALL listesinde mükerrer etiket var",
            DietTags.ALL.size,
            DietTags.ALL.toSet().size,
        )
    }

    @Test
    fun `POPULAR is a subset of ALL`() {
        val all = DietTags.ALL.toSet()
        DietTags.POPULAR.forEach { tag ->
            assertTrue("POPULAR etiketi '$tag' ALL'da yok", tag in all)
        }
    }

    @Test
    fun `CATEGORIZED covers all tags in ALL`() {
        val categorizedTags = DietTags.CATEGORIZED.flatMap { it.tags }.toSet()
        val allTags = DietTags.ALL.toSet()
        assertEquals(
            "CATEGORIZED, ALL ile aynı kümeyi kapsamalı",
            allTags,
            categorizedTags,
        )
    }

    @Test
    fun `CATEGORIZED has no duplicate tags across groups`() {
        val allCategorizedTags = DietTags.CATEGORIZED.flatMap { it.tags }
        assertEquals(
            "CATEGORIZED'da gruplar arası mükerrer etiket var",
            allCategorizedTags.size,
            allCategorizedTags.toSet().size,
        )
    }

    @Test
    fun `ALL is not empty`() {
        assertTrue("ALL boş olmamalı", DietTags.ALL.isNotEmpty())
    }

    @Test
    fun `POPULAR is not empty`() {
        assertTrue("POPULAR boş olmamalı", DietTags.POPULAR.isNotEmpty())
    }
}
