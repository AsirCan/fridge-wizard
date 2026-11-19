package com.fridgewizard.app.presentation.importrecipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Paylaşılan düz metinden tarif bağlantısı ayıklama birim testleri (issue #195).
 *
 * Saf JVM'de koşar; Android çerçevesine bağımlılığı yoktur.
 */
class SharedUrlExtractorTest {

    @Test
    fun `duz adres oldugu gibi doner`() {
        assertEquals(
            "https://ornek.com/tarif/1",
            SharedUrlExtractor.extract("https://ornek.com/tarif/1"),
        )
    }

    @Test
    fun `cumle icindeki paylasim metninden adresi ayiklar`() {
        val shared = "Şu tarife bak https://ornek.com/tarif/1 — Uygulama ile paylaşıldı"

        assertEquals(
            "https://ornek.com/tarif/1",
            SharedUrlExtractor.extract(shared),
        )
    }

    @Test
    fun `sondaki nokta virgul ve diger cumle noktalamalari kirpilir`() {
        assertEquals(
            "https://ornek.com/tarif",
            SharedUrlExtractor.extract("Harika bir tarif: https://ornek.com/tarif."),
        )
        assertEquals(
            "https://ornek.com/tarif",
            SharedUrlExtractor.extract("https://ornek.com/tarif, mutlaka dene!"),
        )
        assertEquals(
            "https://ornek.com/tarif",
            SharedUrlExtractor.extract("https://ornek.com/tarif;?!:"),
        )
    }

    @Test
    fun `parantez ve tirnak icindeki adresin sarmalayicilari kirpilir`() {
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("Tarif burada (https://x.com/a) bulundu"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("[https://x.com/a]"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("<https://x.com/a>"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("\"https://x.com/a\""),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("'https://x.com/a'"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("«https://x.com/a»"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("https://x.com/a}"),
        )
    }

    @Test
    fun `wikipedia tarzindaki dengeli parantezli yol korunur`() {
        val wikiUrl = "https://tr.wikipedia.org/wiki/Foo_(bar)"

        assertEquals(
            wikiUrl,
            SharedUrlExtractor.extract("Kaynak: $wikiUrl"),
        )
        assertEquals(
            wikiUrl,
            SharedUrlExtractor.extract("Bkz. ($wikiUrl)."),
        )
    }

    @Test
    fun `birden fazla gecerli adresten ilki alinir`() {
        val text = "İlk https://ornek.com/bir ve ikinci https://ornek.com/iki"

        assertEquals(
            "https://ornek.com/bir",
            SharedUrlExtractor.extract(text),
        )
    }

    @Test
    fun `ilk aday gecersizse siradaki gecerli adrese gecilir`() {
        val text = "Bozuk https:// ve boş konaklı https:///yol ardından https://ornek.com/dogru"

        assertEquals(
            "https://ornek.com/dogru",
            SharedUrlExtractor.extract(text),
        )
    }

    @Test
    fun `buyuk harf http ve https semasi kabul edilir`() {
        assertEquals(
            "HTTP://ornek.com/tarif",
            SharedUrlExtractor.extract("HTTP://ornek.com/tarif"),
        )
        assertEquals(
            "HTTPS://ornek.com/tarif",
            SharedUrlExtractor.extract("Bak: HTTPS://ornek.com/tarif"),
        )
    }

    @Test
    fun `userinfo iceren adres reddedilir`() {
        assertNull(SharedUrlExtractor.extract("https://user:pass@ornek.com/tarif"))
        assertNull(SharedUrlExtractor.extract("https://user@ornek.com/tarif"))
        assertEquals(
            "https://ornek.com/temiz",
            SharedUrlExtractor.extract("https://user:pass@ornek.com/red https://ornek.com/temiz"),
        )
    }

    @Test
    fun `2048 karakter sinirindaki adres kabul edilir 2049 karakter reddedilir`() {
        val prefix = "https://ornek.com/"
        val exact2048 = prefix + "a".repeat(2048 - prefix.length)
        val over2049 = prefix + "a".repeat(2049 - prefix.length)

        assertEquals(2048, exact2048.length)
        assertEquals(2049, over2049.length)

        assertEquals(exact2048, SharedUrlExtractor.extract(exact2048))
        assertNull(SharedUrlExtractor.extract(over2049))
    }

    @Test
    fun `8192 karakter sinirindan sonra gelen adres yok sayilir`() {
        val padding = "x".repeat(SharedUrlExtractor.MAX_SCAN_LENGTH)
        val afterLimit = "$padding https://ornek.com/tarif"

        assertNull(SharedUrlExtractor.extract(afterLimit))
    }

    @Test
    fun `desteklenmeyen semalar ve semasiz adresler reddedilir`() {
        assertNull(SharedUrlExtractor.extract("javascript:alert(1)"))
        assertNull(SharedUrlExtractor.extract("file:///sdcard/tarif.html"))
        assertNull(SharedUrlExtractor.extract("content://com.ornek.provider/tarif/1"))
        assertNull(SharedUrlExtractor.extract("intent://ornek.com/#Intent;scheme=https;end"))
        assertNull(SharedUrlExtractor.extract("ornek.com/tarif/1"))
        assertNull(SharedUrlExtractor.extract("www.ornek.com/tarif/1"))
    }

    @Test
    fun `null bos ve yalniz bosluk girdileri null doner`() {
        assertNull(SharedUrlExtractor.extract(null))
        assertNull(SharedUrlExtractor.extract(""))
        assertNull(SharedUrlExtractor.extract("   \t\n\r  "))
    }

    @Test
    fun `satir sonu ve sekme ile ayrilmis metinden adresi ayiklar`() {
        val multiline = "Mercimek Çorbası\r\n\thttps://ornek.com/mercimek\nAfiyet olsun"

        assertEquals(
            "https://ornek.com/mercimek",
            SharedUrlExtractor.extract(multiline),
        )
    }

    @Test
    fun `8192 sinirinda bolunen son parca aday sayilmaz sinirdan once biten kabul edilir`() {
        val prefix8100 = "x".repeat(8099) + " "
        assertEquals(8100, prefix8100.length)

        val truncatedUrl = prefix8100 + "https://ornek.com/" + "a".repeat(120)
        assertNull(SharedUrlExtractor.extract(truncatedUrl))

        val earlyUrl = "https://ornek.com/onceki "
        val paddingBefore8100 = "x".repeat(8099 - earlyUrl.length) + " "
        val withPreviousValid = earlyUrl + paddingBefore8100 + "https://ornek.com/" + "a".repeat(120)
        assertEquals(
            "https://ornek.com/onceki",
            SharedUrlExtractor.extract(withPreviousValid),
        )

        val endedBeforeLimit = prefix8100 + "https://ornek.com/tamam " + "y".repeat(200)
        assertEquals(
            "https://ornek.com/tamam",
            SharedUrlExtractor.extract(endedBeforeLimit),
        )
    }

    @Test
    fun `parca icindeki sema oncesi onek atilarak adres ayiklanir`() {
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("bak:https://x.com/a"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("bak—https://x.com/a"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("“https://x.com/a”"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("[tarif](https://x.com/a)"),
        )
        assertEquals(
            "HTTPS://x.com/a",
            SharedUrlExtractor.extract("bak:HTTPS://x.com/a"),
        )
        assertEquals(
            "http://x.com/a",
            SharedUrlExtractor.extract("not:http://x.com/a"),
        )
        assertEquals(
            "https://tr.wikipedia.org/wiki/Foo_(bar)",
            SharedUrlExtractor.extract("[tarif](https://tr.wikipedia.org/wiki/Foo_(bar))"),
        )
    }

    @Test
    fun `unicode tirnak noktalama ve eslesmeyen tam genislik parantezler sondan kirpilir`() {
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("“https://x.com/a”"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("‘https://x.com/a’"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("https://x.com/a“‘"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("https://x.com/a…"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("https://x.com/a。、，！？；："),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("（https://x.com/a）"),
        )
        assertEquals(
            "https://x.com/a",
            SharedUrlExtractor.extract("https://x.com/a）（"),
        )
        assertEquals(
            "https://tr.wikipedia.org/wiki/Foo_(bar)",
            SharedUrlExtractor.extract("（https://tr.wikipedia.org/wiki/Foo_(bar)）。"),
        )
    }
}
