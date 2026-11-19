package com.fridgewizard.app.presentation.share

import com.fridgewizard.app.presentation.importrecipe.SharedUrlExtractor

/**
 * Sistem Paylaş menüsünden (`ACTION_SEND`, `text/plain`) kabul edilen tarif
 * paylaşımı (issue #195, ADR-0014 Karar 7).
 *
 * [sharedUrl] `null` ise paylaşılan düz metin içinde geçerli bir `http`/`https`
 * bağlantısı bulunamamıştır; bu durumda önizleme ekranı boş adres alanı ve
 * bilgilendirici uyarı ile açılır ([sharedWithoutUrl] `true`).
 */
data class IncomingShare(
    val sharedUrl: String?,
) {
    /** Paylaşılan metinde geçerli HTTP/HTTPS adresi bulunamadı mı? */
    val sharedWithoutUrl: Boolean
        get() = sharedUrl == null
}

/**
 * Gelen niyet alanlarından geçerli bir [IncomingShare] ayrıştıran saf yardımcı
 * (issue #195, ADR-0014 Karar 7).
 *
 * `MainActivity` kabuğunda karar mantığı bırakmamak (issue #160) ve
 * `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` gibi cihaz testinde güvenilir biçimde
 * üretilemeyen koşulları saf JVM birim testleriyle doğrulayabilmek için Android
 * `Intent` sınıfına doğrudan bağlanmaz.
 */
object IncomingShareParser {

    /** `android.content.Intent.ACTION_SEND` sabitinin dize karşılığı. */
    internal const val ACTION_SEND = "android.intent.action.SEND"

    /** Paylaşım filtresinde kabul edilen MIME türü (ADR-0014 Karar 7). */
    internal const val MIME_TYPE_TEXT_PLAIN = "text/plain"

    /**
     * `android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` (`0x00100000`)
     * bayrak maskesi. Son Uygulamalar'dan (Recents) dönüşte eski paylaşım
     * niyetinin yeniden işlenmesini engellemek için kullanılır; JVM birim
     * testlerinin Android stub'ına takılmaması amacıyla sabit olarak tanımlanır.
     */
    internal const val FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY = 0x00100000

    /**
     * Gelen niyet alanlarını ADR-0014 Karar 7 kurallarına göre değerlendirir.
     *
     * Aşağıdaki koşullardan herhangi biri geçerliyse `null` döner ve paylaşım
     * işlenmez:
     * - [isRestoredInstance] `true` (`onCreate`'te `savedInstanceState != null`:
     *   döndürme veya süreç ölümünden dönüşte geri yığınını `NavController`
     *   kendisi geri kurar).
     * - [flags] içinde [FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY] biti etkin (Son
     *   Uygulamalar'dan dönüşte ilk paylaşım niyeti yeniden çalıştırılmaz).
     * - [action] [ACTION_SEND] değil.
     * - [mimeType] `null` veya parametreleri (`;` sonrası) atılıp kırpıldığında
     *   büyük/küçük harf duyarsız tam `"text/plain"` eşleşmiyor.
     *
     * Geçerli paylaşım niyetinde [SharedUrlExtractor.extract] ile ilk geçerli
     * HTTP/HTTPS adresi ayıklanır; adres bulunamazsa `IncomingShare(null)`
     * (`sharedWithoutUrl == true`) döner.
     */
    fun parse(
        action: String?,
        mimeType: String?,
        sharedText: CharSequence?,
        flags: Int,
        isRestoredInstance: Boolean,
    ): IncomingShare? {
        if (isRestoredInstance) return null
        if (flags and FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        if (action != ACTION_SEND) return null
        if (!isTextPlainMimeType(mimeType)) return null
        return IncomingShare(sharedUrl = SharedUrlExtractor.extract(sharedText))
    }

    private fun isTextPlainMimeType(mimeType: String?): Boolean {
        val baseType = mimeType?.substringBefore(';')?.trim() ?: return false
        return baseType.equals(MIME_TYPE_TEXT_PLAIN, ignoreCase = true)
    }
}
