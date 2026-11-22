package com.fridgewizard.backend.llm

/**
 * Tek bir BFF isteğinin LLM çağrıları (ilk istek, geçici 5xx yeniden denemeleri
 * ve şema onarım turu) için toplam zaman bütçesi (issue #232).
 *
 * ## Zincir hizalaması ve sayısal gerekçe
 *
 * Uçtan uca zaman aşımı zinciri üç halkadan oluşur:
 *
 * 1. İstemci OkHttp `readTimeout`: **60 sn**.
 * 2. Cloud Run istek zaman aşımı (`.github/workflows/backend-deploy.yml`
 *    `--timeout 60s`): **60 sn** ([CLOUD_RUN_REQUEST_TIMEOUT_MILLIS]).
 * 3. BFF → Gemini toplam LLM son tarihi: **50 sn** ([TOTAL_REQUEST_DEADLINE_MILLIS]).
 *
 * Eski yapılandırmada tek çağrı zaman aşımı 120 sn idi (`Application.kt`);
 * [LlmHttp] 500/502/503/504 yanıtlarında 3 denemeye kadar çıkabiliyor, tarif ve
 * tanıma yolları ise şema hatasında ek bir onarım turu başlatıyordu. En kötü
 * durumda tek istek ~2×3×120 sn LLM trafiği üretebiliyor ve istemci 60 sn'de
 * bağlantıyı kestikten sonra BFF ücretli çağrı yapmaya devam ediyordu.
 *
 * **Ölçüm durumu:** Seçilen değerler olgun bir üretim p95 ölçümüne değil,
 * yukarıdaki zaman aşımı zincirini hizalamaya dayanıyor. Eldeki tek ölçüm eski
 * formülle p95 **27,5 sn** (`n=8`, yalnız 1 başarılı vaka); 19 Kasım koşusunda
 * ise **13/13 hata** alındı. Bu nedenle tek denemenin üst sınırı
 * ([SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS], 30 sn) ölçülen p95'in (27,5 sn) altına
 * indirilmedi; tüm sabitler issue #11'deki ücretli eval ölçümü alındıktan sonra
 * yeniden ayarlanacaktır.
 *
 * - **[TOTAL_REQUEST_DEADLINE_MILLIS] (50 sn):** Cloud Run'ın 60 sn sınırından
 *   10 sn önce dolar; BFF'nin `UPSTREAM_TIMEOUT` (504) yanıtını yazıp istemciye
 *   ulaştırması için yeterli pay bırakır.
 * - **[SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS] (30 sn):** Tek bir Gemini çağrısının
 *   üst sınırı. Eski p95'in (27,5 sn) üzerinde kalarak yavaş ama başarılı
 *   yanıtları erken kesmez; aynı zamanda takılı tek bir çağrının 50 sn'lik tüm
 *   bütçeyi tüketmesini engeller. Ktor `HttpClient`'ın `requestTimeoutMillis`
 *   ve `socketTimeoutMillis` değerleri doğrudan bu sabitten gelir.
 * - **[MIN_REMAINING_FOR_NEW_ATTEMPT_MILLIS] (5 sn):** Yeni bir yeniden deneme
 *   veya şema onarım turu başlatmak için gereken asgari kalan süre. Bundan daha
 *   az süre kalmışken yeni bir Gemini çağrısı başlatmak neredeyse kesin olarak
 *   zaman aşımına düşer ve boşa maliyet üretir.
 * - **[CONNECT_TIMEOUT_MILLIS] (15 sn):** TCP/TLS bağlantı kurma üst sınırı;
 *   her denemede `min(connectTimeoutMillis, attemptTimeoutMillis)` ile sınırlanır.
 */
data class LlmTimeoutBudget(
    val cloudRunRequestTimeoutMillis: Long = CLOUD_RUN_REQUEST_TIMEOUT_MILLIS,
    val totalRequestDeadlineMillis: Long = TOTAL_REQUEST_DEADLINE_MILLIS,
    val singleAttemptMaxTimeoutMillis: Long = SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS,
    val minRemainingForNewAttemptMillis: Long = MIN_REMAINING_FOR_NEW_ATTEMPT_MILLIS,
    val connectTimeoutMillis: Long = CONNECT_TIMEOUT_MILLIS,
) {
    init {
        require(cloudRunRequestTimeoutMillis > 0L) {
            "cloudRunRequestTimeoutMillis pozitif olmalıdır: $cloudRunRequestTimeoutMillis"
        }
        require(totalRequestDeadlineMillis in 1L until cloudRunRequestTimeoutMillis) {
            "totalRequestDeadlineMillis ($totalRequestDeadlineMillis) 0'dan büyük ve " +
                "cloudRunRequestTimeoutMillis ($cloudRunRequestTimeoutMillis) değerinden küçük olmalıdır."
        }
        require(singleAttemptMaxTimeoutMillis in 1L..totalRequestDeadlineMillis) {
            "singleAttemptMaxTimeoutMillis ($singleAttemptMaxTimeoutMillis) " +
                "1..$totalRequestDeadlineMillis aralığında olmalıdır."
        }
        require(minRemainingForNewAttemptMillis in 1L..singleAttemptMaxTimeoutMillis) {
            "minRemainingForNewAttemptMillis ($minRemainingForNewAttemptMillis) " +
                "1..$singleAttemptMaxTimeoutMillis aralığında olmalıdır."
        }
        require(connectTimeoutMillis in 1L..singleAttemptMaxTimeoutMillis) {
            "connectTimeoutMillis ($connectTimeoutMillis) " +
                "1..$singleAttemptMaxTimeoutMillis aralığında olmalıdır."
        }
    }

    /** Bu bütçeyle tek bir BFF isteği için son tarih izleyici başlatır. */
    fun startDeadline(nowMillis: () -> Long = { monotonicNowMillis() }): LlmDeadline =
        LlmDeadline(
            budget = this,
            startedAtMillis = nowMillis(),
            nowMillis = nowMillis,
        )

    companion object {
        /** Cloud Run istek zaman aşımı (`.github/workflows/backend-deploy.yml`: `--timeout 60s`). */
        const val CLOUD_RUN_REQUEST_TIMEOUT_MILLIS: Long = 60_000L

        /**
         * Tek bir BFF isteğinin tüm LLM çağrıları (ilk istek, geçici 5xx
         * yeniden denemeleri ve onarım turu) için toplam son tarih.
         */
        const val TOTAL_REQUEST_DEADLINE_MILLIS: Long = 50_000L

        /**
         * Tek bir Gemini HTTP denemesinin üst sınırı. Eski ölçüm p95'i olan
         * 27,5 sn'nin altında kalmaması için 30 sn seçildi.
         */
        const val SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS: Long = 30_000L

        /**
         * Yeni bir yeniden deneme veya şema onarım turu başlatmak için gereken
         * asgari kalan süre.
         */
        const val MIN_REMAINING_FOR_NEW_ATTEMPT_MILLIS: Long = 5_000L

        /** TCP/TLS bağlantı kurma zaman aşımı üst sınırı. */
        const val CONNECT_TIMEOUT_MILLIS: Long = 15_000L

        /** Üretimde kullanılan varsayılan bütçe. */
        val DEFAULT: LlmTimeoutBudget = LlmTimeoutBudget()

        /** Varsayılan bütçeyle tek bir istek için son tarih izleyici başlatır. */
        fun startDeadline(nowMillis: () -> Long = { monotonicNowMillis() }): LlmDeadline =
            DEFAULT.startDeadline(nowMillis)

        /**
         * Sistem saati atlamalarından etkilenmeyen monotonik milisaniye sayacı.
         * Testler `runTest` sanal zamanını (`currentTime`) veya yapay saati
         * enjekte edebilir.
         */
        fun monotonicNowMillis(): Long = System.nanoTime() / NANOS_PER_MILLI

        private const val NANOS_PER_MILLI: Long = 1_000_000L
    }
}

/**
 * Tek bir BFF isteği boyunca tüm LLM denemeleri ve şema onarım turu arasında
 * paylaşılan son tarih izleyicisi.
 */
class LlmDeadline internal constructor(
    private val budget: LlmTimeoutBudget,
    private val startedAtMillis: Long,
    private val nowMillis: () -> Long,
) {
    /** Yeni deneme/onarım başlatmak için gereken asgari kalan süre (ms). */
    val minRemainingForNewAttemptMillis: Long
        get() = budget.minRemainingForNewAttemptMillis

    /** Bağlantı kurma zaman aşımı üst sınırı (ms). */
    val connectTimeoutMillis: Long
        get() = budget.connectTimeoutMillis

    /** Toplam son tarihten geriye kalan süre (ms); süre dolduğunda 0 döner. */
    fun remainingMillis(): Long {
        val elapsed = (nowMillis() - startedAtMillis).coerceAtLeast(0L)
        return (budget.totalRequestDeadlineMillis - elapsed).coerceAtLeast(0L)
    }

    /**
     * Kalan süre yeni bir deneme veya onarım turu başlatmaya yetiyorsa
     * `min(tek deneme üst sınırı, kalan süre)` değerini, yetmiyorsa `null` döner.
     */
    fun nextAttemptTimeoutMillis(): Long? {
        val remaining = remainingMillis()
        if (remaining < budget.minRemainingForNewAttemptMillis) return null
        return minOf(budget.singleAttemptMaxTimeoutMillis, remaining)
    }

    /** Yeni bir deneme veya onarım turu başlatacak kadar süre kaldı mı. */
    fun canStartNewAttempt(): Boolean = nextAttemptTimeoutMillis() != null

    /**
     * [delayMillis] kadar geri çekilme beklemesinden sonra hâlâ yeni bir deneme
     * başlatacak kadar bütçe kalıp kalmayacağını denetler.
     */
    fun canStartNewAttemptAfter(delayMillis: Long): Boolean {
        val remainingAfterDelay = remainingMillis() - delayMillis.coerceAtLeast(0L)
        return remainingAfterDelay >= budget.minRemainingForNewAttemptMillis
    }
}
