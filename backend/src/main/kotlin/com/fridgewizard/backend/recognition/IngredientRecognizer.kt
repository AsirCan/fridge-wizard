package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.contract.RecognizeResponse

/**
 * Görselden malzeme tanıma (issue #3, ROADMAP §9.3.3).
 *
 * Arayüz [com.fridgewizard.backend.recipe.RecipeGenerator] ile aynı gerekçeye
 * dayanıyor: uygulama modülü tanımanın nasıl yapıldığını bilmez, böylece
 * kontrat testleri gerçek bir model çağrısı olmadan koşabilir.
 *
 * `RecipeGenerator`'dan bir farkı var ve bilinçli: bu çağrı **askıya
 * alınabilir**. `LlmRecipeGenerator` bugün `runBlocking` ile çalışıyor, yani
 * model yanıtı beklerken bir Netty iş parçacığını tutuyor. Tanıma isteği daha
 * büyük bir yük (görsel) taşıdığı ve daha uzun sürdüğü için aynı borcu buraya
 * taşımıyoruz.
 */
interface IngredientRecognizer {

    suspend fun recognize(request: RecognitionRequest): RecognizeResponse
}

/**
 * @param imageBase64 ön işlemeden geçmiş JPEG'in base64'ü (istemci ≤1280px,
 *   %85 kalite üretir — ROADMAP §9.3.2)
 * @param language `tr` veya `en`; **görünen adın** dili. Kanonik kimlik dilden
 *   bağımsızdır.
 */
data class RecognitionRequest(
    val imageBase64: String,
    val language: String,
)

/**
 * Tanımanın sonucu — boş aday listesinin **nedeni**.
 *
 * Boş liste tek başına anlamsızdır: kullanıcı "buzdolabımda hiçbir şey yok mu?"
 * ile "fotoğrafım mı kötü?" arasında kalır. İstemci bu alana göre farklı ve
 * eyleme dönük bir mesaj gösterir.
 */
enum class RecognitionOutcome(val wireValue: String) {
    /** En az bir aday bulundu. */
    OK("ok"),

    /** Görselde yiyecek yok (duvar, evcil hayvan, ekran görüntüsü...). */
    NO_FOOD("no-food"),

    /** Yiyecek var ama ayırt edilemedi: bulanık, karanlık, çok uzak. */
    UNCLEAR("unclear"),
    ;

    companion object {
        fun fromWire(value: String?): RecognitionOutcome =
            entries.firstOrNull { it.wireValue == value?.trim()?.lowercase() } ?: OK
    }
}
