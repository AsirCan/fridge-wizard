package com.fridgewizard.app.core.common

/** Test edilebilir zaman kaynağı (ROADMAP 8 / 2.5). */
fun interface EpochClock {
    fun nowMillis(): Long
}

/** Üretim varsayılanı: sistem saati. */
class SystemEpochClock : EpochClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
