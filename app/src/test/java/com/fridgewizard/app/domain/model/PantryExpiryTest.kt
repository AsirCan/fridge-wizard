package com.fridgewizard.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * SKT vurgu kuralı (issue #21). Bugün parametre olduğu için testler cihaz
 * saatine bağlı değildir ve gece yarısı sınırında kırılgan olmaz.
 */
class PantryExpiryTest {

    private val today = 20_000L

    @Test
    fun `SKT yoksa vurgu yok`() {
        assertEquals(PantryExpiryStatus.NONE, PantryExpiry.statusOf(null, today))
    }

    @Test
    fun `dunku SKT gecmis sayilir`() {
        assertEquals(PantryExpiryStatus.EXPIRED, PantryExpiry.statusOf(today - 1, today))
    }

    @Test
    fun `bugun son gun henuz gecmis degil`() {
        assertEquals(PantryExpiryStatus.SOON, PantryExpiry.statusOf(today, today))
    }

    @Test
    fun `esik icindeki tarihler yaklasiyor sayilir`() {
        for (offset in 0..PantryExpiry.SOON_THRESHOLD_DAYS) {
            assertEquals(
                "gun farki $offset",
                PantryExpiryStatus.SOON,
                PantryExpiry.statusOf(today + offset, today),
            )
        }
    }

    @Test
    fun `esigin bir gun otesi normal sayilir`() {
        assertEquals(
            PantryExpiryStatus.OK,
            PantryExpiry.statusOf(today + PantryExpiry.SOON_THRESHOLD_DAYS + 1, today),
        )
    }
}
