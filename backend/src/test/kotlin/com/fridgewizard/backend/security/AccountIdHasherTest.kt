package com.fridgewizard.backend.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Google `sub` -> dahili hesap kimliği (issue #103, ADR-0021).
 *
 * Kimlik hem **kararlı** olmak zorunda (aynı hesap her zaman aynı kova) hem de
 * ham `sub`'ı geri vermemeli (ADR-0008 Karar 2: belirteç kişisel veri taşımaz).
 */
class AccountIdHasherTest {

    private val salt = "a".repeat(AccountIdHasher.MIN_SALT_LENGTH)

    @Test
    fun `ayni sub ayni kimligi verir`() {
        val hasher = AccountIdHasher(salt)
        assertEquals(hasher.hash("112233445566"), hasher.hash("112233445566"))
    }

    @Test
    fun `farkli sub farkli kimlik verir`() {
        val hasher = AccountIdHasher(salt)
        assertNotEquals(hasher.hash("112233445566"), hasher.hash("112233445567"))
    }

    @Test
    fun `kimlik ham sub icermez`() {
        val subject = "112233445566778899000"
        assertTrue(!AccountIdHasher(salt).hash(subject).contains(subject))
    }

    @Test
    fun `tuz degisince kimlik degisir`() {
        // Kayda değer: bu, tuz rotasyonunun neden bir migrasyon işi olduğunu
        // gösteriyor (ADR-0021, acik kalanlar).
        val first = AccountIdHasher(salt).hash("112233445566")
        val second = AccountIdHasher("b".repeat(AccountIdHasher.MIN_SALT_LENGTH)).hash("112233445566")
        assertNotEquals(first, second)
    }

    @Test
    fun `kimlik guvenli talep desenine uyar`() {
        // AccessTokenService yükü elle kuruyor; kimlik JSON'u bozmamalı.
        val id = AccountIdHasher(salt).hash("112233445566")
        assertTrue("Yalnız hex bekleniyor: $id", Regex("[a-f0-9]{32}").matches(id))
    }

    @Test
    fun `kisa tuz ile kurulamaz`() {
        assertThrows(IllegalArgumentException::class.java) { AccountIdHasher("kisa") }
    }
}
