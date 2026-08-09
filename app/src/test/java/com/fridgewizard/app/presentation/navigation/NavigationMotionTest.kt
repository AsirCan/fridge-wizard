package com.fridgewizard.app.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ekran geçişinin hangi harekete düşeceğini belirleyen sınıflandırma
 * (issue #25). Yanlış sınıflandırma sessiz bir hatadır: uygulama çalışır ama
 * sekme değişimi "yeni ekran açıldı" gibi görünür.
 */
class NavigationMotionTest {
    private val topLevel = setOf(
        IngredientsRoute::class.qualifiedName!!,
        SavedRecipesRoute::class.qualifiedName!!,
        ShoppingListRoute::class.qualifiedName!!,
        SettingsRoute::class.qualifiedName!!,
    )

    @Test
    fun topLevelRouteNamesMatchTheBottomBarTabs() {
        // Alt gezinme listesinden türetiliyor; sekme eklenip geçiş tarafı
        // güncellenmezse burada patlar.
        assertEquals(topLevel, topLevelRouteNames)
    }

    @Test
    fun tabToTabIsLateral() {
        assertTrue(
            NavigationMotion.isLateral(
                topLevelRoutes = topLevel,
                fromRoute = IngredientsRoute::class.qualifiedName,
                toRoute = SettingsRoute::class.qualifiedName,
            ),
        )
    }

    @Test
    fun tabToFullScreenFlowIsNotLateral() {
        assertFalse(
            NavigationMotion.isLateral(
                topLevelRoutes = topLevel,
                fromRoute = IngredientsRoute::class.qualifiedName,
                toRoute = RecipesRoute::class.qualifiedName,
            ),
        )
    }

    @Test
    fun backFromFlowToTabIsNotLateral() {
        assertFalse(
            NavigationMotion.isLateral(
                topLevelRoutes = topLevel,
                fromRoute = PantryRoute::class.qualifiedName,
                toRoute = IngredientsRoute::class.qualifiedName,
            ),
        )
    }

    @Test
    fun theSameTabIsNotLateral() {
        // `launchSingleTop` aynı sekmeye tekrar basmayı zaten yutar; yine de
        // buradan bir geçiş üretilmemeli.
        assertFalse(
            NavigationMotion.isLateral(
                topLevelRoutes = topLevel,
                fromRoute = SavedRecipesRoute::class.qualifiedName,
                toRoute = SavedRecipesRoute::class.qualifiedName,
            ),
        )
    }

    @Test
    fun unknownRoutesFallBackToTheStackTransition() {
        // Argümanlı rotalarda (tarif detayı) Navigation adın sonuna kalıp
        // ekler; eşleşmeyen ad sekme sayılmamalı.
        assertFalse(NavigationMotion.isLateral(topLevel, null, IngredientsRoute::class.qualifiedName))
        assertFalse(NavigationMotion.isLateral(topLevel, IngredientsRoute::class.qualifiedName, null))
        assertFalse(
            NavigationMotion.isLateral(
                topLevelRoutes = topLevel,
                fromRoute = SavedRecipesRoute::class.qualifiedName,
                toRoute = SavedRecipeDetailRoute::class.qualifiedName + "/{recipeId}",
            ),
        )
    }
}
