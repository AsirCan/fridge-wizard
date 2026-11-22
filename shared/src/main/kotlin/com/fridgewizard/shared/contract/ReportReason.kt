package com.fridgewizard.shared.contract

/**
 * Yapay zekâ tarafından üretilen tarifin kullanıcı tarafından bildirilme nedeni
 * (issue #235, ADR-0025).
 *
 * İstemci ve sunucu tel üzerinde aynı enum adını paylaşır (ADR-0006 Karar 3).
 */
enum class ReportReason {
    /** Zararlı, tehlikeli veya gıda güvenliği açısından riskli içerik. */
    HARMFUL,

    /** Eksik, hatalı veya yanıltıcı alerjen uyarısı. */
    WRONG_ALLERGEN,

    /** Uygunsuz, saldırgan veya gıda dışı içerik. */
    INAPPROPRIATE,

    /** Hatalı tarif, mantıksız miktar/adım veya bozuk çıktı. */
    INCORRECT,

    /** Yukarıdaki kategorilere uymayan diğer sorunlar. */
    OTHER,
    ;

    companion object {
        /** Tel değerini eşler; tanınmayan değerler `null` döner (400 reddi için). */
        fun fromWire(raw: String?): ReportReason? =
            raw?.trim()?.let { candidate -> entries.firstOrNull { it.name == candidate } }
    }
}
