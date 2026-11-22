package com.fridgewizard.backend.report

import com.fridgewizard.backend.redis.RedisClient
import com.fridgewizard.backend.redis.RedisReply
import com.fridgewizard.backend.redis.RedisUnavailableException
import com.fridgewizard.shared.contract.ReportRequestLimits
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * [RedisContentReportStore] birim testleri: 90 gün TTL, dizin güncellemesi ve
 * Redis kesintisinde bellek içi yedek davranışı (issue #235, ADR-0025).
 */
class RedisContentReportStoreTest {

    private val now = Instant.parse("2026-11-22T15:00:00Z")

    private val sampleReport = StoredContentReport(
        reportId = "rep-123",
        reportedAt = now.toString(),
        reason = "HARMFUL",
        comment = "Çiğ tavuk uyarısı yok.",
        promptVersion = "prompt-v2",
        schemaVersion = "1.0",
        language = "tr",
        recipe = StoredReportedRecipe(
            title = "Tavuk Salatası",
            description = "Hızlı salata",
            ingredients = listOf(StoredReportedIngredient("Tavuk", 200.0, "g")),
            steps = listOf("Doğrayın ve karıştırın."),
            allergenWarnings = emptyList(),
        ),
    )

    @Test
    fun `bildirimi 90 gun TTL ile yazar ve zaman dizinini gunceller`() = runTest {
        val commands = mutableListOf<List<String>>()
        val fakeClient = object : RedisClient {
            override suspend fun command(vararg args: String): RedisReply {
                commands += args.toList()
                return RedisReply.Text("OK")
            }

            override fun close() {}
        }

        val store = RedisContentReportStore(client = fakeClient, clock = { now })
        store.save(sampleReport)

        val expectedTtlSeconds = (ReportRequestLimits.RETENTION_DAYS.toLong() * 86_400L).toString()
        assertEquals(4, commands.size)

        val setCmd = commands[0]
        assertEquals("SET", setCmd[0])
        assertEquals("fw:report:rep-123", setCmd[1])
        assertTrue("JSON payload reportId taşımalı", setCmd[2].contains("\"reportId\":\"rep-123\""))
        assertEquals("EX", setCmd[3])
        assertEquals(expectedTtlSeconds, setCmd[4])

        val zaddCmd = commands[1]
        assertEquals(listOf("ZADD", "fw:reports:index", now.toEpochMilli().toString(), "rep-123"), zaddCmd)

        val pruneCmd = commands[2]
        assertEquals("ZREMRANGEBYSCORE", pruneCmd[0])
        assertEquals("fw:reports:index", pruneCmd[1])
        assertEquals("-inf", pruneCmd[2])

        val expireCmd = commands[3]
        assertEquals(listOf("EXPIRE", "fw:reports:index", expectedTtlSeconds), expireCmd)
    }

    @Test
    fun `redis erisilemediginde bellek ici yedek depoya duser`() = runTest {
        val unavailableClient = object : RedisClient {
            override suspend fun command(vararg args: String): RedisReply {
                throw RedisUnavailableException("bağlantı koptu")
            }

            override fun close() {}
        }
        val fallback = InMemoryContentReportStore()
        val store = RedisContentReportStore(
            client = unavailableClient,
            fallback = fallback,
            clock = { now },
        )

        store.save(sampleReport)

        assertEquals(listOf(sampleReport), fallback.snapshot())
    }
}
