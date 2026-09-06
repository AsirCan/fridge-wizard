package com.fridgewizard.app.core.model

import com.fridgewizard.app.core.common.SearchText

/**
 * Bir adımda geçen malzemeleri tarifin malzeme listesinden seçer (issue #149).
 *
 * Pişirme modunda adım kartının üstünde "bu adımda ne, ne kadar" rozetleri
 * gösteriliyor. Miktar tarifin **ölçeklenmiş** hâlinden geldiği için
 * (`RecipeScaler`) kullanıcı porsiyonu değiştirdiğinde adım kartındaki miktar
 * da onunla birlikte değişir — eşleştirme burada, ölçekleme orada, ikisi
 * birbirini bilmiyor.
 *
 * ## Eşleştirme neden düz metin araması değil
 *
 * Türkçe adım metinleri malzemeyi çekim ekiyle yazıyor: "kekiği ekleyin",
 * "kaşarı rendeleyin". Düz `contains` ile "Kekik" ⊄ "kekiği" — ünsüz yumuşaması
 * (k→ğ) kelimenin **son harfini** değiştiriyor. Ölçüldü: fikstür tarifinde düz
 * arama üç adımın hiçbirinde tek bir malzeme bulmuyordu, yani özellik boş bir
 * rozet şeridi olarak görünürdü.
 *
 * Bu yüzden eşleşme **gövde önekiyle** yapılır: malzeme adının son harfi atılır
 * ve adım metnindeki bir kelimenin o önekle başlaması aranır. "kekik" → "keki",
 * "kekigi".startsWith("keki") ✓. Katlama [SearchText.fold] ile yapılır ki
 * aksan ve noktalı/noktasız I ayrımı burada da arama ekranındakiyle **aynı**
 * kuralı izlesin.
 *
 * Gövde en az [MIN_STEM_LENGTH] harf olmalı; kısa adlar ("un", "tuz", "su")
 * için önek araması yanlış eşleşme üretirdi ("un" → "unutmayın"). Onlar tam
 * kelime olarak aranır.
 *
 * ## Kapsamadığı
 *
 * Eş anlamlılar ve tür adları eşleşmez: "Kaşar peyniri" yazan bir malzeme
 * "peyniri rendeleyin" adımında **bulunur** (ikinci kelimeden), ama "peyniri"
 * yerine "beyaz peynir" yazsaydı ayırt edilemezdi. Yanlış rozet göstermektense
 * göstermemek tercih edildi: adım metninin kendisi zaten ekranda ve asıl
 * kaynak odur; rozet bir kolaylıktır, tek bilgi kaynağı değil.
 */
object RecipeStepIngredients {

    /**
     * Önek araması için gereken en kısa gövde. Üç harften kısa gövdeler
     * ("un" → "u") neredeyse her kelimeye uyar.
     */
    const val MIN_STEM_LENGTH = 4

    /**
     * [step]'te adı geçen malzemeler; tarifteki sırayı korur ve eldeki
     * malzemeler eksiklerden önce gelir.
     */
    fun forStep(recipe: Recipe, step: RecipeStep): List<RecipeIngredient> {
        val words = SearchText.fold(step.text)
            .split(*SEPARATORS)
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()

        return (recipe.usedIngredients + recipe.missingIngredients)
            .filter { ingredient -> ingredient.appearsIn(words) }
    }

    private fun RecipeIngredient.appearsIn(stepWords: List<String>): Boolean =
        SearchText.fold(name)
            .split(*SEPARATORS)
            .filter { it.isNotEmpty() }
            .any { namePart -> stepWords.any { it.matchesNamePart(namePart) } }

    private fun String.matchesNamePart(namePart: String): Boolean =
        if (namePart.length >= MIN_STEM_LENGTH) {
            startsWith(namePart.dropLast(1))
        } else {
            this == namePart
        }

    /**
     * Kelime ayraçları. Noktalama da ayraç: "kekiği," ile "kekiği" aynı
     * kelimedir ve virgül gövde eşleşmesini bozardı.
     */
    private val SEPARATORS = arrayOf(
        " ", "\t", "\n", ",", ".", ";", ":", "(", ")", "/", "-", "–", "—", "\"", "'",
    )
}
