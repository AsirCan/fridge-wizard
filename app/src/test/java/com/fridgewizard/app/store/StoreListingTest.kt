package com.fridgewizard.app.store

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mağaza metinlerinin Play'in **karakter sınırlarına** uyduğunu denetler
 * (issue #8).
 *
 * Sınır aşıldığında Play Console metni kabul etmez; kusurun görüldüğü tek yer
 * yükleme anıdır. Metinler `docs/store-listing.md`'de bloklar hâlinde duruyor
 * ve bu test onları oradan okuyor — yani belge, kopyalanacak kaynağın kendisi
 * ve aynı zamanda denetlenen şey. İkisi ayrı olsaydı biri sessizce eskirdi.
 *
 * Sayılan birim **karakter, bayt değil.** Türkçe metinde "ğ", "ş", "ı" UTF-8'de
 * iki bayt tutar; bayt sayan bir denetim kısa açıklamayı gereksiz yere reddeder.
 * Kotlin'in `String.length`'i UTF-16 kod birimi sayar ve bu metinlerde
 * karakterle örtüşür (BMP dışı karakter, ör. emoji yok — [emojisiz] testi bunu
 * sabitliyor).
 */
class StoreListingTest {

    private val listing: String by lazy {
        val file = File("..").resolve("docs/store-listing.md")
        assertTrue("mağaza metinleri bulunamadı: ${file.absolutePath}", file.isFile)
        file.readText()
    }

    @Test
    fun `basliklar sinirin altinda`() {
        assertWithinLimit("store:title-tr", StoreTextLimits.TITLE)
        assertWithinLimit("store:title-en", StoreTextLimits.TITLE)
    }

    @Test
    fun `kisa aciklamalar sinirin altinda`() {
        assertWithinLimit("store:short-tr", StoreTextLimits.SHORT_DESCRIPTION)
        assertWithinLimit("store:short-en", StoreTextLimits.SHORT_DESCRIPTION)
    }

    @Test
    fun `uzun aciklamalar sinirin altinda`() {
        assertWithinLimit("store:full-tr", StoreTextLimits.FULL_DESCRIPTION)
        assertWithinLimit("store:full-en", StoreTextLimits.FULL_DESCRIPTION)
    }

    /**
     * Altı bloğun altısı da var mı. Bir blok etiketi değişirse ya da silinirse
     * yukarıdaki testler "bulunamadı" diye düşer — ama bu test niçin düştüğünü
     * tek bakışta söyler.
     */
    @Test
    fun `iki dilde de uc alan da var`() {
        val expected = listOf(
            "store:title-tr", "store:short-tr", "store:full-tr",
            "store:title-en", "store:short-en", "store:full-en",
        )
        val missing = expected.filterNot { listing.contains("```$it") }
        assertEquals("Eksik mağaza metni bloğu: $missing", emptyList<String>(), missing)
    }

    /**
     * Metinlerde BMP dışı karakter (emoji vb.) olmamalı.
     *
     * İki nedenle: `String.length` böyle bir karakteri **iki** sayar ve sınır
     * denetimi olduğundan katı olur; ayrıca Play başlık ve kısa açıklamada
     * emoji kullanımını kısıtlıyor. Madde imi olarak kullanılan `•` BMP
     * içindedir ve sorun değildir.
     */
    @Test
    fun `metinlerde BMP disi karakter yok`() {
        listOf(
            "store:title-tr", "store:short-tr", "store:full-tr",
            "store:title-en", "store:short-en", "store:full-en",
        ).forEach { id ->
            val text = block(id)
            val surrogates = text.filter { it.isSurrogate() }
            assertTrue(
                "$id içinde BMP dışı karakter var (${surrogates.length} yarım kod birimi); " +
                    "karakter sayımı yanıltıcı olur ve Play emoji kullanımını kısıtlıyor.",
                surrogates.isEmpty(),
            )
        }
    }

    private fun assertWithinLimit(id: String, limit: Int) {
        val text = block(id)
        assertTrue("$id boş", text.isNotBlank())
        assertTrue(
            "$id: ${text.length} karakter, sınır $limit. " +
                "Metin docs/store-listing.md içinde kısaltılmalı.",
            text.length <= limit,
        )
    }

    /** ```` ```<id> ```` ile başlayan blok gövdesini döndürür. */
    private fun block(id: String): String {
        val opening = "```$id"
        val start = listing.indexOf(opening)
        assertTrue("blok bulunamadı: $opening (docs/store-listing.md)", start >= 0)
        val bodyStart = listing.indexOf('\n', start) + 1
        val end = listing.indexOf("\n```", bodyStart)
        assertTrue("blok kapatılmamış: $opening", end > bodyStart)
        return listing.substring(bodyStart, end).trim()
    }
}

/**
 * Play Console'un metin alanı sınırları.
 *
 * Kaynak: [Play Console yardım — mağaza kaydı](https://support.google.com/googleplay/android-developer/answer/9859455)
 * (3 Eylül 2026'da okundu). Sayılar tek yerde tutuluyor; Play değiştirdiğinde
 * burası güncellenir ve kapı yeni sınıra göre koşar.
 */
internal object StoreTextLimits {
    const val TITLE = 30
    const val SHORT_DESCRIPTION = 80
    const val FULL_DESCRIPTION = 4000
}
