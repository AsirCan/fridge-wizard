package com.fridgewizard.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Cuisines] veri yapısı invariantları: mükerrer olmaması, POPULAR ⊆ ALL,
 * CATEGORIZED'ın ALL'u tam kapsaması.
 */
class CuisinesTest {

    @Test
    fun `ALL has no duplicates`() {
        assertEquals(
            "ALL listesinde mükerrer mutfak var",
            Cuisines.ALL.size,
            Cuisines.ALL.toSet().size,
        )
    }

    @Test
    fun `POPULAR is a subset of ALL`() {
        val all = Cuisines.ALL.toSet()
        Cuisines.POPULAR.forEach { cuisine ->
            assertTrue("POPULAR mutfak '$cuisine' ALL'da yok", cuisine in all)
        }
    }

    @Test
    fun `CATEGORIZED covers all cuisines in ALL`() {
        val categorizedCuisines = Cuisines.CATEGORIZED.flatMap { it.cuisines }.toSet()
        val allCuisines = Cuisines.ALL.toSet()
        assertEquals(
            "CATEGORIZED, ALL ile aynı kümeyi kapsamalı",
            allCuisines,
            categorizedCuisines,
        )
    }

    @Test
    fun `CATEGORIZED has no duplicate cuisines across groups`() {
        val allCategorizedCuisines = Cuisines.CATEGORIZED.flatMap { it.cuisines }
        assertEquals(
            "CATEGORIZED'da gruplar arası mükerrer mutfak var",
            allCategorizedCuisines.size,
            allCategorizedCuisines.toSet().size,
        )
    }

    @Test
    fun `ALL is not empty`() {
        assertTrue("ALL boş olmamalı", Cuisines.ALL.isNotEmpty())
    }

    @Test
    fun `POPULAR is not empty`() {
        assertTrue("POPULAR boş olmamalı", Cuisines.POPULAR.isNotEmpty())
    }
}
