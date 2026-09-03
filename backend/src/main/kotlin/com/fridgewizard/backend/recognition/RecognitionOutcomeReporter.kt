package com.fridgewizard.backend.recognition

import java.util.concurrent.atomic.AtomicLong
import org.slf4j.LoggerFactory
import org.slf4j.MDC

/**
 * Tanıma sonucunu yapılandırılmış log alanı olarak yayar (issue #108).
 *
 * **Neden bu ölçüm, cihaz üstü ön kapıdan önce geliyor.** Issue #108 ML Kit ile
 * bir ön kapı öneriyor: gıda içermeyen fotoğraf sunucuya hiç gitmesin. Aynı
 * issue kendi kabul ölçütünde şunu da söylüyor:
 *
 * > Ön kapının değeri **ölçülmeden** kabul edilmemeli: kaç çağrı gerçekten
 * > engellendi? Bu sayı düşükse eklenen APK boyutu ve karmaşıklık kendini
 * > ödemiyor demektir ve katmanı kaldırmak da geçerli bir sonuçtur.
 *
 * O sayı bugüne kadar **elde edilemiyordu.** Sunucu `outcome` alanını istemciye
 * döndürüyor ama hiçbir yere yazmıyordu; `no-food` oranının ne olduğunu kimse
 * bilmiyordu. Yani ön kapı kararı ancak tahminle verilebilirdi — ve issue tam
 * olarak bunu yasaklıyor.
 *
 * Bu sınıf ölçümü mümkün kılar: her tanıma çağrısında sonucu log satırına
 * yazar, böylece log tabanlı bir metrik `no-food` / `unclear` / `ok` dağılımını
 * verir. Ön kapı kararı ondan sonra veriyle alınır.
 *
 * **Kişisel veri yazılmaz.** Alanlar yalnız sonuç etiketi ve aday sayısı;
 * görsel, malzeme adı ya da güven skoru **loglanmaz** — gizlilik politikası
 * § 3.3'ün taahhüdü (`RequestLoggingTest` bunu ayrıca sabitliyor).
 */
class RecognitionOutcomeReporter {

    private val logger = LoggerFactory.getLogger(RecognitionOutcomeReporter::class.java)

    private val okCount = AtomicLong()
    private val noFoodCount = AtomicLong()
    private val unclearCount = AtomicLong()

    /**
     * [outcome] sonucunu yayar ve kümülatif sayaçları günceller.
     *
     * @param candidateCount döndürülen aday sayısı. Sonuçla birlikte anlam
     *   kazanır: `ok` + 1 aday ile `ok` + 8 aday farklı deneyimlerdir ve
     *   ikisinin oranı ön kapının kesmemesi gereken durumu tarif eder.
     */
    fun report(outcome: RecognitionOutcome, candidateCount: Int) {
        val total = when (outcome) {
            RecognitionOutcome.OK -> okCount.incrementAndGet()
            RecognitionOutcome.NO_FOOD -> noFoodCount.incrementAndGet()
            RecognitionOutcome.UNCLEAR -> unclearCount.incrementAndGet()
        }

        MDC.put(FIELD_OUTCOME, outcome.wireValue)
        MDC.put(FIELD_CANDIDATES, candidateCount.toString())
        MDC.put(FIELD_CUMULATIVE, total.toString())
        try {
            logger.info(
                "Tanıma sonucu: outcome=${outcome.wireValue} aday=$candidateCount",
            )
        } finally {
            MDC_KEYS.forEach(MDC::remove)
        }
    }

    /** Test ve sağlık uç noktası için kümülatif özet. */
    fun snapshot(): Snapshot = Snapshot(
        ok = okCount.get(),
        noFood = noFoodCount.get(),
        unclear = unclearCount.get(),
    )

    /**
     * @property blockableRatio Cihaz üstü ön kapının **en iyi ihtimalle**
     *   engelleyebileceği çağrı oranı. `no-food` üst sınırdır: kusursuz bir ön
     *   kapı bile yalnız gıda içermeyen fotoğrafı kesebilir — `unclear`
     *   fotoğrafta gıda **vardır**, yalnız ayırt edilememiştir ve kesilmesi
     *   kullanıcının gerçek isteğini reddetmek olurdu.
     */
    data class Snapshot(val ok: Long, val noFood: Long, val unclear: Long) {
        val total: Long get() = ok + noFood + unclear
        val blockableRatio: Double get() = if (total == 0L) 0.0 else noFood.toDouble() / total
    }

    private companion object {
        const val FIELD_OUTCOME = "recognitionOutcome"
        const val FIELD_CANDIDATES = "recognitionCandidates"
        const val FIELD_CUMULATIVE = "recognitionOutcomeCount"
        val MDC_KEYS = listOf(FIELD_OUTCOME, FIELD_CANDIDATES, FIELD_CUMULATIVE)
    }
}
