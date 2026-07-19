package com.fridgewizard.app.domain.model

/**
 * Ayarlar ekranında sunulan standart diyet etiketleri (Faz 6b F1).
 * Değerler API kontratına giden kanonik kimliklerdir; UI etiketleri
 * TR/EN kaynaklardan çözülür. Kontrat serbest etikete de izin verir,
 * bu liste yalnız yerleşik seçenekleri tanımlar.
 */
object DietTags {
    const val VEGETARIAN = "vegetarian"
    const val VEGAN = "vegan"
    const val GLUTEN_FREE = "gluten-free"
    const val LACTOSE_FREE = "lactose-free"

    val STANDARD = listOf(VEGETARIAN, VEGAN, GLUTEN_FREE, LACTOSE_FREE)
}
