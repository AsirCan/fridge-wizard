package com.fridgewizard.backend.eval

/**
 * Canlı AI eval raporlarındaki p95 gecikmeyi rollout eşikleriyle karşılaştıran
 * sabitler ve saf değerlendirme yardımcısı (issue #238).
 *
 * Eşiklerin kaynağı `docs/rollout-izleme.md` (ve uyumlu uyarı tablosu
 * `docs/backend-monitoring.md`) belgesidir; değerlerin belgeyle tutarlılığı
 * [RolloutLatencyThresholdsTest] ile doğrulanır:
 * - `/api/v1/recipes/generate` (`/api/v1/...`): v1.0 kapısı `< 15 sn`
 *   ([GENERATE_GATE_MS]), uzun vadeli hedef ve alarm `< 8 sn` ([GENERATE_TARGET_MS]).
 * - `/api/v1/ingredients/recognize`: önerilen v1.0 kapısı `< 20 sn`
 *   ([RECOGNIZE_GATE_MS]), uzun vadeli hedef tanımlı değil (`null`); eşik ilk
 *   staging ölçümüyle (#178) doğrulanacaktır.
 *
 * Bu değerlendirme yalnızca raporlama amaçlıdır; eval örneklemi küçük olduğu
 * için kapı kurmaz ve koşuyu düşürmez.
 */
internal object RolloutLatencyThresholds {

    /** `/api/v1/recipes/generate` v1.0 rollout kapısı: p95 < 15 sn (katı küçük). */
    const val GENERATE_GATE_MS: Long = 15_000L

    /** `/api/v1/recipes/generate` uzun vadeli hedef ve alarm eşiği: p95 < 8 sn. */
    const val GENERATE_TARGET_MS: Long = 8_000L

    /** `/api/v1/ingredients/recognize` önerilen v1.0 kapısı: p95 < 20 sn. */
    const val RECOGNIZE_GATE_MS: Long = 20_000L

    /**
     * p95 gecikme ölçümünün rollout kapısı ve hedefiyle karşılaştırma sonucu.
     *
     * Sabit adları (`name`) `report.json` çıktısına yazıldığı için kararlılık
     * amacıyla ASCII tutulur; Markdown raporlarında Türkçe [label] kullanılır.
     *
     * @property label Markdown eval raporlarına yazılan Türkçe sonuç etiketi.
     */
    enum class Status(val label: String) {
        OLCUM_YOK("ölçüm yok"),
        KAPI_ASILDI("kapı aşıldı"),
        KAPIDAN_GECTI_HEDEF_ASILDI("kapıdan geçti, hedef aşıldı"),
        HEDEFIN_ALTINDA("hedefin altında"),
        KAPIDAN_GECTI("kapıdan geçti"),
    }

    /**
     * Verilen [p95Ms] değerini katı küçük (`<`) kuralıyla [gateMs] kapısı ve
     * varsa [targetMs] hedefiyle karşılaştırır.
     *
     * [p95Ms] `null` ise (ölçüm veya vaka yoksa) [Status.OLCUM_YOK] döner.
     */
    fun evaluate(
        p95Ms: Long?,
        gateMs: Long,
        targetMs: Long? = null,
    ): Status {
        require(gateMs > 0L) { "Kapı eşiği pozitif olmalı: $gateMs" }
        if (targetMs != null) {
            require(targetMs in 1L until gateMs) {
                "Hedef eşik ($targetMs) 0'dan büyük ve kapıdan ($gateMs) küçük olmalı."
            }
        }
        if (p95Ms == null) return Status.OLCUM_YOK
        require(p95Ms >= 0L) { "p95 gecikme negatif olamaz: $p95Ms" }

        return when {
            p95Ms >= gateMs -> Status.KAPI_ASILDI
            targetMs == null -> Status.KAPIDAN_GECTI
            p95Ms < targetMs -> Status.HEDEFIN_ALTINDA
            else -> Status.KAPIDAN_GECTI_HEDEF_ASILDI
        }
    }

    /** `/api/v1/recipes/generate` eşikleriyle p95 değerini değerlendirir. */
    fun evaluateGenerate(p95Ms: Long?): Status = evaluate(
        p95Ms = p95Ms,
        gateMs = GENERATE_GATE_MS,
        targetMs = GENERATE_TARGET_MS,
    )

    /** `/api/v1/ingredients/recognize` önerilen eşiğiyle p95 değerini değerlendirir. */
    fun evaluateRecognize(p95Ms: Long?): Status = evaluate(
        p95Ms = p95Ms,
        gateMs = RECOGNIZE_GATE_MS,
        targetMs = null,
    )
}
