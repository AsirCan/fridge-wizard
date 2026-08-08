package com.fridgewizard.backend.llm

import com.fridgewizard.backend.validation.ContentGuard
import com.fridgewizard.backend.validation.ValidatedRecipeRequest

/**
 * LLM için sistem talimatı (`systemInstruction`) ve kullanıcı istemini (`contents`)
 * sağlayıcıdan bağımsız ve güvenli bir şekilde inşa eden sınıf (Prompt Injection koruması).
 */
object LlmPromptBuilder {

    fun buildSystemInstruction(): LlmContent {
        val systemText = """
            Sen uzman bir şef ve buzdolabı tarif sihirbazısın.
            Görevin: Kullanıcının elindeki mevcut malzemeleri ve kısıtlamaları kullanarak lezzetli, pratik ve güvenli yemek tarifleri oluşturmaktır.

            Kurallar:
            1. Yalnızca gıda maddeleri ve yemek pişirme ile ilgili istekleri yanıtla. Gıda dışı maddeler (temizlik malzemesi, kimyasal vb.) verilirse bunları kesinlikle tarifte kullanma.
            2. Verilen malzemeleri maksimum verimle kullan. Kullanıcı eksik malzemeleri de belirtmişse, sadece çok gerekli 1-2 eksik temel malzemeyi tarife dahil et.
            3. Alerjen uyarısı ve diyet tercihlerine (%100) uyum sağla.
            4. Yanıtın SADECE istenen JSON Schema yapısında olmalıdır.
            5. Malzeme birimleri standart Türkçe/İngilizce birimler olmalıdır (bardak, yemek kaşığı, çay kaşığı, diş, gram, ml, adet vb.).
        """.trimIndent()

        return LlmContent(
            parts = listOf(LlmPart(text = systemText)),
        )
    }

    fun buildUserContent(request: ValidatedRecipeRequest): LlmContent {
        val ingredientsText = request.ingredients.joinToString(", ") { ing ->
            val qtyStr = ing.quantity?.let { " $it" } ?: ""
            val unitStr = ing.unit?.canonical?.let { " $it" } ?: ""
            "${ContentGuard.sanitizeEcho(ing.name)}$qtyStr$unitStr"
        }

        val userPromptBuilder = StringBuilder()
        userPromptBuilder.appendLine("Dil: ${request.language}")
        userPromptBuilder.appendLine("Mevcut Malzemeler: $ingredientsText")
        userPromptBuilder.appendLine("Porsiyon: ${request.servings}")

        request.maxTimeMinutes?.let {
            userPromptBuilder.appendLine("Azami Süre: $it dakika")
        }

        if (request.dietTags.isNotEmpty()) {
            userPromptBuilder.appendLine("Diyet Tercihleri: ${request.dietTags.joinToString(", ")}")
        }

        if (request.allergens.isNotEmpty()) {
            val safeAllergens = request.allergens.map(ContentGuard::sanitizeEcho)
            userPromptBuilder.appendLine("ALERJEN UYARISI (KESİNLİKLE KULLANMA): ${safeAllergens.joinToString(", ")}")
        }

        request.cuisine?.let {
            userPromptBuilder.appendLine("Tercih Edilen Mutfak: ${ContentGuard.sanitizeEcho(it)}")
        }

        userPromptBuilder.appendLine("\nLütfen bu bilgilere göre nefis bir tarif oluştur.")

        return LlmContent(
            role = "user",
            parts = listOf(LlmPart(text = userPromptBuilder.toString())),
        )
    }

    fun buildRepairContent(originalResponseText: String, errorDescription: String): LlmContent {
        val repairPrompt = """
            Ürettiğin son tarif JSON çıktısı aşağıdaki doğrulama hatasını aldı:
            Hata: $errorDescription

            Önceki Yanıtın:
            $originalResponseText

            Lütfen bu hatayı düzelterek eksiksiz ve geçerli JSON Schema yapısında yeniden tarif üret.
        """.trimIndent()

        return LlmContent(
            role = "user",
            parts = listOf(LlmPart(text = repairPrompt)),
        )
    }
}
