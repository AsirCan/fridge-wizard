package com.fridgewizard.app.core.model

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
 *
 * Görünürlük notu (ADR-0017): tek modüllüyken `internal` idi ve `PantryViewModel`
 * de aynı modülde olduğu için erişebiliyordu. Modül ayrımından sonra bu erişim
 * derleme hatası verdi — yani anahtarın **modülün genel API'si** olduğu ortaya
 * çıktı: kiler ekranı da malzeme adını aynı kuralla eşleştiriyor. `internal`
 * kalsaydı çağıran taraf kendi normalizasyonunu yazardı ve iki kural ayrışırdı.
 */
fun ingredientNameKey(name: String): String = name.trim().lowercase()
