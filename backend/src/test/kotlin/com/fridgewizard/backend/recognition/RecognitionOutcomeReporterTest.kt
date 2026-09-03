package com.fridgewizard.backend.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tanıma sonucu ölçümünün doğruluğunu denetler (issue #108).
 *
 * Ölçümün amacı tek: cihaz üstü ön kapının **değerini** ölçülebilir kılmak.
 * Issue #108 kendi kabul ölçütünde ön kapının ölçülmeden kabul edilmemesini
 * istiyor; bu sayı olmadan karar tahminle verilirdi.
 */
class RecognitionOutcomeReporterTest {

    @Test
    fun `sonuclar ayri ayri sayiliyor`() {
        val reporter = RecognitionOutcomeReporter()

        reporter.report(RecognitionOutcome.OK, candidateCount = 3)
        reporter.report(RecognitionOutcome.OK, candidateCount = 1)
        reporter.report(RecognitionOutcome.NO_FOOD, candidateCount = 0)
        reporter.report(RecognitionOutcome.UNCLEAR, candidateCount = 0)

        val snapshot = reporter.snapshot()
        assertEquals(2, snapshot.ok)
        assertEquals(1, snapshot.noFood)
        assertEquals(1, snapshot.unclear)
        assertEquals(4, snapshot.total)
    }

    /**
     * Engellenebilir oran **yalnız** `no-food`'dan hesaplanır.
     *
     * `unclear` fotoğrafta gıda **vardır**, yalnız ayırt edilememiştir
     * (bulanık, karanlık, uzak). Cihaz üstü bir ön kapı onu keserse
     * kullanıcının gerçek isteğini reddetmiş olur — issue #108'in kendi
     * uyarısı: *"yanlış kesme, gerçek bir buzdolabı fotoğrafını reddetmek
     * demektir ve bu, gereksiz bir çağrıdan daha kötü bir kullanıcı
     * deneyimidir."*
     *
     * Oranı `no-food + unclear` üzerinden hesaplamak ön kapının değerini
     * olduğundan büyük gösterirdi ve karar o şişirilmiş sayıyla verilirdi.
     */
    @Test
    fun `engellenebilir oran yalniz no-food uzerinden hesaplanir`() {
        val reporter = RecognitionOutcomeReporter()

        repeat(7) { reporter.report(RecognitionOutcome.OK, candidateCount = 2) }
        reporter.report(RecognitionOutcome.NO_FOOD, candidateCount = 0)
        repeat(2) { reporter.report(RecognitionOutcome.UNCLEAR, candidateCount = 0) }

        // 1 / 10 — unclear dahil edilseydi 3 / 10 görünürdü.
        assertEquals(0.1, reporter.snapshot().blockableRatio, 0.0001)
    }

    /** Hiç çağrı yokken sıfıra bölme olmamalı. */
    @Test
    fun `cagri yokken oran sifir`() {
        assertEquals(0.0, RecognitionOutcomeReporter().snapshot().blockableRatio, 0.0001)
    }

    /**
     * Bilinmeyen bir `outcome` değeri ön kapının değerini **şişirmemeli**.
     *
     * Model sözleşme dışı bir değer döndürebilir. [RecognitionOutcome.fromWire]
     * onu `OK`'e düşürüyor — bu davranış bu ölçümden önce vardı ve ölçüm için
     * de doğru yön: bilinmeyen bir değer `no-food` sayılsaydı, ön kapının
     * değeri modelin şema ihlalleriyle büyür ve karar şişirilmiş bir sayıyla
     * verilirdi. `OK`'e düşmek oranı olduğundan **küçük** gösterir; ölçüm
     * hatası ön kapı lehine değil aleyhine çalışır.
     */
    @Test
    fun `bilinmeyen sonuc no-food sayilmaz`() {
        val reporter = RecognitionOutcomeReporter()

        reporter.report(RecognitionOutcome.fromWire("bilinmeyen-deger"), candidateCount = 0)

        val snapshot = reporter.snapshot()
        assertEquals("bilinmeyen değer no-food sayılmamalı", 0, snapshot.noFood)
        assertTrue("engellenebilir oran şişmemeli", snapshot.blockableRatio == 0.0)
    }
}
