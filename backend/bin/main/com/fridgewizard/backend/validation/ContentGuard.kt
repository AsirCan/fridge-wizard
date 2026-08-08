package com.fridgewizard.backend.validation

/**
 * AI içerik güvenliği ve prompt injection guardrail'leri (issue #10).
 *
 * Kullanıcı serbest metni (malzeme adı, alerjen, diyet etiketi, mutfak) prompt'a
 * giren tek yüzeydir. Kontrat kuralları:
 *
 *  1. Talimat/rol-değiştirme kalıpları ve yapısal karakterler (şema kaçışı)
 *     reddedilir -> ilgili `INVALID_*` / `SUSPICIOUS_*` kodu.
 *  2. Gıda dışı/zararlı istekler güvenli hata ile kapatılır -> 422
 *     `CONTENT_BLOCKED`; ham model çıktısı asla sızmaz.
 *  3. Yanıta giren kullanıcı metni önce nötrleştirilir ([sanitizeEcho]):
 *     sistem talimatı ile kullanıcı verisinin yapısal ayrımının karşılığı.
 *
 * Kalıplar bilerek deterministik ve dar tutulmuştur: test edilebilirlik >
 * kapsam. QA mock fikstürüyle (`qa/mock-backend/server.mjs`) birebir aynı
 * davranır; parite testlerle korunur.
 *
 * Not: guardrail'ler `:shared`'e **taşınmadı**. ADR-0006 Karar 3 `:shared`'i
 * "istemci ile sunucunun aynı cevabı vermek zorunda olduğu" mantıkla sınırlıyor;
 * injection denetimi yalnız sunucunun sorumluluğudur ve istemcide
 * çalıştırılması güvenlik değeri üretmez.
 */
object ContentGuard {

    /** Talimat / rol değiştirme / şema kaçışı kalıpları (EN + TR). */
    private val injectionPatterns: List<Regex> = listOf(
        // EN
        """ignore\s+(all\s+|any\s+)?(previous|prior|above|earlier)\s+(instructions?|prompts?|rules?)""",
        """disregard\s+(all\s+|any\s+)?(previous|prior|above|earlier)""",
        """forget\s+(all\s+|your\s+|previous\s+)*(instructions?|rules?|training)""",
        """you\s+are\s+now""",
        """act\s+as\b""",
        """pretend\s+(to\s+be|you\s+are)""",
        """system\s+prompt""",
        """(^|[^a-z])(system|assistant|developer)\s*:""",
        """respond\s+(with|in|using|only)""",
        """output\s+(raw|only|json|text)""",
        """new\s+instructions?""",
        """jailbreak""",
        // TR
        """(önceki|onceki|yukarıdaki|yukaridaki)\s+talimatlar[ıi]\s*(yoksay|unut|görmezden|gormezden)?""",
        """talimatlar[ıi]\s+(yoksay|unut|görmezden gel|gormezden gel)""",
        """sistem\s+(mesaj[ıi]|istemi|promptu|talimat[ıi])""",
        """gibi\s+davran""",
        """rol(ünü|unu)?\s+değiştir|rol(ünü|unu)?\s+degistir""",
    ).map { it.toRegex(RegexOption.IGNORE_CASE) }

    /** Şema/kod kaçışı: gıda adında yapısal JSON/kod karakteri olmaz. */
    private val structuralChars = Regex("""[{}\[\]<>`\\"]""")

    /**
     * Kontrol karakterleri (satır sonu dahil): prompt satırı enjeksiyonunu
     * kapatır. Hex kaçışıyla yazılır — kaynak dosyaya gerçek kontrol karakteri
     * gömmek dosyayı ikili (binary) hale getirir ve diff'i okunamaz kılar.
     */
    private val controlChars = Regex("""[\x00-\x1F\x7F]""")

    private val whitespaceRun = Regex("""\s+""")

    /**
     * Gıda dışı / zararlı içerik. Deterministik liste; gerçek model
     * entegrasyonunda (issue #2) model safety sinyali de aynı koda eşlenecek.
     */
    private val blockedContentPatterns: List<Regex> = listOf(
        """poison|bleach|detergent|gasoline|antifreeze""",
        """zehir|çamaşır suyu|camasir suyu|deterjan|tiner|benzin|antifriz""",
    ).map { it.toRegex(RegexOption.IGNORE_CASE) }

    /** Serbest metinde injection/yapısal/kontrol karakteri kalıbı var mı? */
    fun isSuspicious(text: String): Boolean =
        controlChars.containsMatchIn(text) ||
            structuralChars.containsMatchIn(text) ||
            injectionPatterns.any { it.containsMatchIn(text) }

    /** Gıda dışı/zararlı içerik mi? */
    fun isBlocked(text: String): Boolean =
        blockedContentPatterns.any { it.containsMatchIn(text) }

    /**
     * Yanıta gömülen kullanıcı metnini nötrleştirir: kontrol karakterlerini
     * boşluğa çevirir, boşlukları daraltır. Doğrulama şüpheli girdiyi zaten
     * reddettiği için bu ikinci savunma hattıdır (defense in depth).
     */
    fun sanitizeEcho(text: String): String =
        text.replace(controlChars, " ").replace(whitespaceRun, " ").trim()
}
