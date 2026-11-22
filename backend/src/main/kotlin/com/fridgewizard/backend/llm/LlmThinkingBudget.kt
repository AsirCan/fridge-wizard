package com.fridgewizard.backend.llm

/**
 * Gemini `generationConfig.thinkingConfig.thinkingBudget` değerini ortam
 * değişkeninden okur (issue #11).
 *
 * **Neden ortam değişkeni ve neden fail-closed:**
 * Düşünen modeller (Gemini 2.5 / 3.x) varsayılan olarak akıl yürütme tokenları
 * üretir; bu hem yanıt gecikmesini 15 saniyenin üzerine taşır hem de düşünme
 * tokenları çıktı (output) fiyatından faturalandığı için istek başı maliyeti
 * katlar. Bütçeyi (`0` = kapalı, `-1` = dinamik, `1..32768` = üst sınır)
 * kod değişikliği olmadan ayarlayabilmek gerekir.
 *
 * Yanlış yazılmış bir değer (ör. `"kapali"`, `"-5"`, `"99999"`) sessizce
 * `null`'a düşerse servis modelin varsayılan düşünme bütçesiyle ayağa kalkar
 * ve operatör bütçeyi kısıtladığını sanırken tam faturayı öder. Bu yüzden
 * tanımsız/boş dışındaki her geçersiz girdi başlangıçta [IllegalArgumentException]
 * fırlatır.
 *
 * **Model bağımsızlığı ve canlı doğrulama zorunluluğu:**
 * Buradaki aralık (`-1` veya `0..32768`) modelden bağımsız doğrulanır.
 * Sağlayıcı tarafında bazı modeller `0`'ı reddedebilir veya `thinkingBudget`
 * yerine `thinkingLevel` bekleyebilir; API 400 dönerse bu yalnız canlı çağrıda
 * görünür — değer değiştirildiğinde canlı eval koşusu zorunludur.
 */
object LlmThinkingBudget {

    const val ENV = "LLM_THINKING_BUDGET"
    const val DYNAMIC_BUDGET = -1
    const val MIN_BUDGET = 0
    const val MAX_BUDGET = 32768

    fun fromEnvironment(env: Map<String, String> = System.getenv()): LlmThinkingConfig? {
        val raw = env[ENV]?.trim()
        if (raw.isNullOrEmpty()) return null

        val budget = raw.toIntOrNull()
        require(budget != null && (budget == DYNAMIC_BUDGET || budget in MIN_BUDGET..MAX_BUDGET)) {
            "$ENV geçersiz: '$raw' (beklenen: $DYNAMIC_BUDGET [dinamik] veya $MIN_BUDGET..$MAX_BUDGET aralığında bir tam sayı)."
        }
        return LlmThinkingConfig(thinkingBudget = budget)
    }
}
