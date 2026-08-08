package com.fridgewizard.shared.contract

/**
 * Tarif üretim isteğinin sınır değerleri (ROADMAP §10.2 girdi sözleşmesi).
 *
 * ADR-0006 Karar 3: istemci bu sınırları kullanıcıya anında geri bildirim için,
 * sunucu ise reddetme kararı için uygular — **ikisi aynı cevabı vermek
 * zorundadır**. Daha önce `RecipeRequest` companion'ında tanımlıydı ve QA
 * mock'undaki karşılıklarıyla elle eşitleniyordu; sınıfın kendi yorumu bunu
 * kabul ediyordu ("Sınır değerleri backend API kontratıyla birebir aynıdır").
 * Tek kaynak artık burasıdır.
 *
 * İhlaller [ValidationCode] üretir.
 */
object RecipeRequestLimits {
    /** [ValidationCode.TOO_MANY_INGREDIENTS] eşiği. */
    const val MAX_INGREDIENTS = 50

    /** [ValidationCode.INVALID_INGREDIENT_NAME] uzunluk üst sınırı. */
    const val MAX_INGREDIENT_NAME_LENGTH = 80

    /** [ValidationCode.TOO_MANY_ALLERGENS] eşiği. */
    const val MAX_ALLERGENS = 10

    /** Alerjen, diyet etiketi ve mutfak alanlarının ortak uzunluk sınırı. */
    const val MAX_PREFERENCE_LENGTH = 40

    /** [ValidationCode.INVALID_SERVINGS] geçerli aralığı. */
    val SERVINGS_RANGE = 1..12

    /** [ValidationCode.INVALID_MAX_TIME] geçerli aralığı (dakika). */
    val MAX_TIME_RANGE = 5..480
}
