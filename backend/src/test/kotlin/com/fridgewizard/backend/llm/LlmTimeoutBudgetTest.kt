package com.fridgewizard.backend.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [LlmTimeoutBudget] ve [LlmDeadline] sabit/sınır sözleşmeleri (issue #232).
 *
 * Değerler ölçüm gelene kadar zincir hizalamasını korur:
 * istemci OkHttp (60 sn) = Cloud Run (60 sn) > toplam LLM son tarihi (50 sn)
 * ≥ tek deneme üst sınırı (30 sn ≥ eski p95 27,5 sn) > asgari kalan süre (5 sn) > 0.
 */
class LlmTimeoutBudgetTest {

    @Test
    fun `varsayilan sabitler zincir hizalamasi iliskisini korur`() {
        val cloudRun = LlmTimeoutBudget.CLOUD_RUN_REQUEST_TIMEOUT_MILLIS
        val total = LlmTimeoutBudget.TOTAL_REQUEST_DEADLINE_MILLIS
        val singleAttempt = LlmTimeoutBudget.SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS
        val minRemaining = LlmTimeoutBudget.MIN_REMAINING_FOR_NEW_ATTEMPT_MILLIS
        val connect = LlmTimeoutBudget.CONNECT_TIMEOUT_MILLIS

        assertEquals(60_000L, cloudRun)
        assertTrue(
            "Toplam son tarih ($total ms) Cloud Run sınırından ($cloudRun ms) küçük olmalı",
            total < cloudRun,
        )
        assertTrue(
            "Sunucunun hata yanıtı yazabilmesi için Cloud Run ile arasında anlamlı pay kalmalı",
            cloudRun - total >= 5_000L,
        )
        assertTrue(
            "Tek deneme üst sınırı ($singleAttempt ms) toplam son tarihi ($total ms) aşmamalı",
            singleAttempt <= total,
        )
        assertTrue(
            "Tek deneme üst sınırı ($singleAttempt ms) eski p95 ölçümünün (27 500 ms) altında olmamalı",
            singleAttempt >= 27_500L,
        )
        assertTrue(
            "Yeni deneme/onarım için asgari kalan süre ($minRemaining ms) pozitif olmalı",
            minRemaining > 0L,
        )
        assertTrue(
            "Asgari kalan süre ($minRemaining ms) tek deneme üst sınırından ($singleAttempt ms) küçük olmalı",
            minRemaining < singleAttempt,
        )
        assertTrue(
            "Bağlantı zaman aşımı ($connect ms) 1..$singleAttempt ms aralığında olmalı",
            connect in 1L..singleAttempt,
        )
    }

    @Test
    fun `tek deneme zaman asimi ust sinir ile kalan surenin kucugudur`() {
        var now = 1_000L
        val deadline = LlmTimeoutBudget.startDeadline { now }

        // Başlangıçta kalan 50 sn; tek deneme üst sınırı 30 sn.
        assertEquals(50_000L, deadline.remainingMillis())
        assertEquals(30_000L, deadline.nextAttemptTimeoutMillis())
        assertTrue(deadline.canStartNewAttempt())

        // 25 sn geçti -> kalan 25 sn < 30 sn -> tek deneme 25 sn'ye daralır.
        now += 25_000L
        assertEquals(25_000L, deadline.remainingMillis())
        assertEquals(25_000L, deadline.nextAttemptTimeoutMillis())

        // 20 sn daha geçti -> kalan tam 5 sn (asgari sınır) -> hâlâ başlayabilir.
        now += 20_000L
        assertEquals(5_000L, deadline.remainingMillis())
        assertEquals(5_000L, deadline.nextAttemptTimeoutMillis())
        assertTrue(deadline.canStartNewAttempt())

        // 1 ms daha geçti -> kalan 4 999 ms < 5 000 ms -> yeni deneme/onarım başlamaz.
        now += 1L
        assertEquals(4_999L, deadline.remainingMillis())
        assertNull(deadline.nextAttemptTimeoutMillis())
        assertFalse(deadline.canStartNewAttempt())
    }

    @Test
    fun `geri cekilme sonrasi kalan sure asgarinin altina dusecekse yeni deneme baslatilmaz`() {
        var now = 0L
        val deadline = LlmTimeoutBudget.startDeadline { now }

        now = 44_600L // kalan: 5 400 ms
        assertTrue(deadline.canStartNewAttemptAfter(400L))
        assertFalse(deadline.canStartNewAttemptAfter(500L))
    }

    @Test
    fun `gecersiz butce iliskileri IllegalArgumentException firlatir`() {
        assertFailsWithIllegalArgument {
            LlmTimeoutBudget(
                cloudRunRequestTimeoutMillis = 60_000L,
                totalRequestDeadlineMillis = 60_000L,
            )
        }
        assertFailsWithIllegalArgument {
            LlmTimeoutBudget(
                totalRequestDeadlineMillis = 40_000L,
                singleAttemptMaxTimeoutMillis = 45_000L,
            )
        }
        assertFailsWithIllegalArgument {
            LlmTimeoutBudget(minRemainingForNewAttemptMillis = 0L)
        }
    }

    private fun assertFailsWithIllegalArgument(block: () -> Unit) {
        try {
            block()
            fail("IllegalArgumentException bekleniyordu")
        } catch (_: IllegalArgumentException) {
            // beklenen
        }
    }
}
