package com.fridgewizard.backend.recognition

import com.fridgewizard.backend.llm.LlmJsonSchema

/**
 * Tanıma yanıtı için Structured Outputs şeması (`recognition-v1`).
 *
 * Şema, modelin serbest metin yerine sabit biçimde yanıt vermesini sağlar.
 * Yine de **doğrulama atlanmaz** ([RecognitionResponseValidator]): şema alan
 * adlarını ve tiplerini garanti eder, değerlerin anlamlı olduğunu değil —
 * güven skoru 7,4 gelebilir, ad boş olabilir, aynı malzeme üç kez sayılabilir.
 *
 * **Kanonik kimlik modelden istenmiyor.** Bilerek: model uydurduğu bir kimliği
 * kararlılıkla tekrar etmez ve kullanıcının kilerindeki kayıtlar sürüm sürüm
 * kayardı. Kimlik [IngredientNormalizer] tarafından kural tabanlı üretilir.
 */
object RecognitionSchema {

    const val SCHEMA_VERSION = "recognition-v1"

    /**
     * İstem sürümü. [RecognitionPromptBuilder] metni her değiştiğinde artar;
     * `RecognitionPromptVersionGateTest` bunu unutulamaz hale getirir.
     *
     * | Sürüm | Ne değişti |
     * |---|---|
     * | v1.0 | İlk istem: rol + altı kural, sıfır örnek |
     * | v1.1 | Bölge bölge tarama sırası, sınır durumları, miktar daraltıldı |
     */
    const val PROMPT_VERSION = "recognition-prompt-v1.1"

    fun buildSchema(): LlmJsonSchema {
        val candidateSchema = LlmJsonSchema(
            type = "OBJECT",
            properties = mapOf(
                "name" to LlmJsonSchema(
                    type = "STRING",
                    description = "Malzemenin yaygin adi, tekil ve nitelemesiz",
                ),
                "confidence" to LlmJsonSchema(
                    type = "NUMBER",
                    description = "0 ile 1 arasinda guven skoru",
                ),
                "estimatedQuantity" to LlmJsonSchema(
                    type = "NUMBER",
                    description = "Gorulen yaklasik miktar; emin degilsen bos birak",
                ),
                "estimatedUnit" to LlmJsonSchema(
                    type = "STRING",
                    description = "Miktarin birimi (adet, g, ml, demet ...)",
                ),
            ),
            required = listOf("name", "confidence"),
        )

        return LlmJsonSchema(
            type = "OBJECT",
            description = "Buzdolabi gorselinden malzeme adaylari",
            properties = mapOf(
                "outcome" to LlmJsonSchema(
                    type = "STRING",
                    description = "ok | no-food | unclear",
                ),
                "candidates" to LlmJsonSchema(type = "ARRAY", items = candidateSchema),
            ),
            required = listOf("outcome", "candidates"),
        )
    }
}
