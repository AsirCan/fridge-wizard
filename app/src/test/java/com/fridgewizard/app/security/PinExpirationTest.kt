package com.fridgewizard.app.security

import com.fridgewizard.app.BuildConfig
import com.fridgewizard.app.data.remote.CertificatePinningConfig
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pin-set'in süre sonu denetimi (issue #37 kabul ölçütü: "pin süresi dolmadan
 * uyarı mekanizması").
 *
 * Süresi geçmiş bir pin-set sessiz bir tuzaktır: platform o tarihten sonra
 * pinlemeyi **uygulamaz**, yani sürüm korunuyor sanılır. Bu yüzden denetim iki
 * yerde: build yapılandırması süresi geçmiş pin-set'le derlemeyi kırar ve
 * son [WARNING_THRESHOLD_DAYS] güne girildiğinde uyarır; buradaki test ise
 * derlenmiş APK'nın taşıdığı değeri denetler.
 *
 * **Bugünkü kapsam sınırı:** üretim adresi henüz yapılandırılmadığı için
 * (`https://api.invalid/` yer tutucusu) `BuildConfig.API_PINS` boştur ve süre
 * denetimi çalışacak bir veri bulamaz. Test bunu gizlemez — boş yapılandırmanın
 * *tutarlı* olduğunu doğrular ve pinler geldiği gün asıl denetim kendiliğinden
 * devreye girer. TEST_LOG.md bu sınırı ayrı satırda kaydeder.
 */
class PinExpirationTest {

    @Test
    fun `pin yapilandirmasi eksiksiz ya da bostur`() {
        val pins = BuildConfig.API_PINS
        val host = BuildConfig.API_PIN_HOST
        val expiration = BuildConfig.API_PINS_EXPIRATION

        if (pins.isEmpty()) {
            assertEquals("pinsiz derlemede konak da boş olmalı", "", host)
            assertEquals("pinsiz derlemede son kullanma tarihi de boş olmalı", "", expiration)
            assertNull(
                "pinsiz derlemede pinleyici kurulmamalı",
                CertificatePinningConfig.create(host, pins),
            )
        } else {
            assertTrue("pinli derlemede konak boş olamaz", host.isNotEmpty())
            assertTrue("pinli derlemede son kullanma tarihi boş olamaz", expiration.isNotEmpty())
        }
    }

    @Test
    fun `yapilandirilmis pin-set suresi dolmaya yakin degil`() {
        val expiration = BuildConfig.API_PINS_EXPIRATION
        if (expiration.isEmpty()) return

        val expirationDate = try {
            LocalDate.parse(expiration)
        } catch (e: DateTimeParseException) {
            throw AssertionError("pin son kullanma tarihi yyyy-MM-dd olmalı: $expiration", e)
        }
        val remainingDays = ChronoUnit.DAYS.between(LocalDate.now(), expirationDate)

        assertTrue(
            "pin-set'inin süresi $expiration tarihinde doluyor ($remainingDays gün kaldı). " +
                "Rotasyonu başlatın: docs/pin-rotasyon-runbook.md",
            remainingDays >= WARNING_THRESHOLD_DAYS,
        )
    }

    private companion object {
        /**
         * Sertifika yenileme + mağaza incelemesi + kademeli rollout birlikte
         * haftalar sürer; 30 gün bu zincirin sığdığı en dar penceredir.
         */
        const val WARNING_THRESHOLD_DAYS = 30L
    }
}
