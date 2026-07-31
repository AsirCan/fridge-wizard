package com.fridgewizard.app.domain.model

/**
 * Malzeme adının eşleştirme anahtarı.
 *
 * Hem alışveriş listesi birleştirmesi ([ShoppingListMerger]) hem kiler
 * birleştirmesi ([PantryMerger]) bunu kullanır. İki yerde farklı normalizasyon
 * olması, aynı malzemenin bir akışta birleşip diğerinde birleşmemesi demek
 * olurdu — kullanıcı açısından açıklanamaz bir tutarsızlık.
 *
 * Not: bilerek yalnız kırpma + küçük harf yapar. İç boşlukların daraltılması
 * ("taze  domates" ↔ "taze domates") mantıklı bir iyileştirme olurdu ama
 * mevcut alışveriş listesi davranışını değiştirir; ayrı ele alınmalıdır.
 */
internal fun ingredientNameKey(name: String): String = name.trim().lowercase()
