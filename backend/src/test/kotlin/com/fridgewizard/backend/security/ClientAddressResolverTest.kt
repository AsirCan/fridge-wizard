package com.fridgewizard.backend.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Adres kotasının anahtarını üreten çözücünün sözleşmesi (denetim bulgusu K3).
 *
 * Bu sınıfın tek işi, **saldırganın yazabildiği** bir başlıktan güvenilir bir
 * kova anahtarı çıkarmak. Testlerin çoğu bu yüzden "uydurulan değer ne olursa
 * olsun aynı kovaya düşülür" iddiasını kanıtlıyor: buradaki bir gevşeme, adres
 * kotasını tamamen anlamsızlaştırır ve bunu yalnız fatura büyüyünce fark
 * ederiz.
 */
class ClientAddressResolverTest {

    /** Test vekilinin TCP eşi; hiçbir testte istemci adresiyle karışmamalı. */
    private val peer = "169.254.1.1"

    private val hops1 = ClientAddressResolver(1)

    // --- Vekilsiz sunucu ---------------------------------------------------

    /**
     * Önünde vekil yokken başlığa güvenmek, saldırganın her istekte başka bir
     * adres yazıp kotayı atlaması demek olurdu. Başlık **hiç okunmamalı**.
     */
    @Test
    fun `vekil yoksa baslik hic okunmaz`() {
        val resolved = ClientAddressResolver.DIRECT.resolve("198.51.100.9", listOf("203.0.113.7"))

        assertEquals("198.51.100.9", resolved)
        assertEquals(
            "Başlık yok sayılmalıydı: vekilsiz sunucu onu okuyamaz",
            ClientAddressResolver.DIRECT.resolve("198.51.100.9", emptyList()),
            resolved,
        )
    }

    // --- Tek vekil ---------------------------------------------------------

    @Test
    fun `tek vekil arkasinda sondaki adres secilir`() {
        assertEquals("203.0.113.7", hops1.resolve(peer, listOf("203.0.113.7")))
    }

    /**
     * `X-Forwarded-For` liste biçiminde de gelebilir. İstemci listenin başına
     * istediği değerleri yazabilir; yalnız **bizim** vekilin eklediği son değer
     * güvenilirdir.
     */
    @Test
    fun `basliga uydurulan onek degerler yok sayilir`() {
        val resolved = hops1.resolve(peer, listOf("1.1.1.1, 8.8.8.8, 203.0.113.7"))

        assertEquals("203.0.113.7", resolved)
    }

    /**
     * Başlık birden çok satırda gelebilir. Vekiller değeri her satırın sonuna
     * eklediği için satır sırası korunarak birleştirilmelidir; ters çevirmek
     * yanlış değeri — yani uydurulabilir olanı — seçmek olurdu.
     */
    @Test
    fun `birden cok baslik satiri sirayla birlestirilir`() {
        assertEquals("203.0.113.7", hops1.resolve(peer, listOf("1.1.1.1", "203.0.113.7")))
    }

    // --- İki vekil ---------------------------------------------------------

    @Test
    fun `iki vekil arkasinda sondan ikinci adres secilir`() {
        val resolver = ClientAddressResolver(2)

        val resolved = resolver.resolve(peer, listOf("6.6.6.6, 203.0.113.7, 35.191.0.1"))

        assertEquals("203.0.113.7", resolved)
    }

    // --- Güvenli düşüş -----------------------------------------------------

    /**
     * Zincir beklenen vekil sayısından kısaysa istek bizim vekillerimizden
     * geçmemiştir (ya da başlık bozuktur). O durumda uydurulabilir bir değere
     * güvenmek yerine doğrudan eş kullanılır; yoksa başlığı hiç göndermeyen ve
     * kotası dolan istemci yeni bir kovaya atlardı.
     */
    @Test
    fun `zincir vekil sayisindan kisaysa ese donulur`() {
        assertEquals("Zincir 1 eleman, 2 vekil bekleniyor", peer, ClientAddressResolver(2).resolve(peer, listOf("203.0.113.7")))
        assertEquals("Başlık yok", peer, hops1.resolve(peer, emptyList()))
        assertEquals("Yalnız ayraç ve boşluk", peer, hops1.resolve(peer, listOf(" , ")))
    }

    // --- Sayısal olmayan değerler ------------------------------------------

    /**
     * Başlıktaki değer istemciden geliyor. Onu çözümlemeye kalkmak, her isteği
     * saldırganın seçtiği bir ad için DNS sorgusuna çevirirdi (DNS üzerinden
     * amplifikasyon ve gecikme). Bu yüzden yalnız sayısal adres kabul edilir;
     * geri kalan her şey eşe düşer.
     */
    @Test
    fun `sayisal olmayan degerler reddedilir`() {
        listOf(
            "ornek.test",
            "beef",
            "localhost",
            "unknown",
            "203.0.113.999",
            "1.2.3",
            "fe80::1%eth0", ".::1",
        ).forEach { raw ->
            assertEquals("'$raw' eşe düşmeliydi", peer, hops1.resolve(peer, listOf(raw)))
        }
    }

    // --- Port ve parantezler -----------------------------------------------

    @Test
    fun `port ve koseli parantezler adresten ayrilir`() {
        assertEquals("203.0.113.7", hops1.resolve(peer, listOf("203.0.113.7:51234")))
        assertEquals("2001:db8:1:2::/64", hops1.resolve(peer, listOf("[2001:db8:1:2::5]:443")))
    }

    // --- IPv6 /64 kovası ---------------------------------------------------

    /**
     * Bir IPv6 abonesine genellikle bütün bir /64 verilir; tek cihaz o aralıktan
     * 2^64 adres üretebilir. Tam adres anahtar olsaydı her istek yeni kovaya
     * düşer ve adres kotası hiçbir şey sınırlamazdı.
     */
    @Test
    fun `ipv6 adresleri 64 oneginde birlesir`() {
        val first = hops1.resolve(peer, listOf("2001:db8:1:2::1"))
        val second = hops1.resolve(peer, listOf("2001:db8:1:2:ffff:ffff:ffff:ffff"))
        val other = hops1.resolve(peer, listOf("2001:db8:1:3::1"))

        assertEquals("2001:db8:1:2::/64", first)
        assertEquals("Aynı /64 içindeki iki adres tek kovada olmalı", first, second)
        assertNotEquals("Farklı /64 ayrı kova olmalı", first, other)
    }

    /**
     * Aynı istemcinin IPv4 ve IPv4-eşlenmiş IPv6 yazımı iki ayrı kova
     * olmamalı; yoksa iki yazımdan birini seçen saldırgan kotayı ikiye katlar.
     */
    @Test
    fun `ipv4 e eslenmis ipv6 ipv4 sayilir`() {
        assertEquals("203.0.113.7", hops1.resolve(peer, listOf("::ffff:203.0.113.7")))
    }

    // --- Eş adresin kanonikleştirilmesi ------------------------------------

    /**
     * Vekil arkasında olmayan çağıranın adresi de aynı biçime getirilmelidir:
     * aksi halde IPv6 eşi ham hâliyle anahtar olur ve /64 kuralı yalnız vekil
     * arkasında geçerli olurdu.
     */
    @Test
    fun `es adresi da kanoniklestirilir`() {
        assertEquals(
            "2001:db8:1:2::/64",
            ClientAddressResolver.DIRECT.resolve("2001:db8:1:2::abcd", emptyList()),
        )
        assertEquals(
            "Çözülemeyen eş ham hâliyle kullanılır",
            "localhost",
            ClientAddressResolver.DIRECT.resolve("localhost", emptyList()),
        )
    }

    // --- Yapılandırma sınırları -------------------------------------------

    /** Sınır dışı değer sessizce kırpılırsa servis farklı bir kovaya döner. */
    @Test
    fun `gecersiz vekil sayisi reddedilir`() {
        assertThrows(IllegalArgumentException::class.java) {
            ClientAddressResolver(-1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ClientAddressResolver(ClientAddressResolver.MAX_TRUSTED_PROXY_HOPS + 1)
        }
    }

    /**
     * `canonical` çözücünün iç sözleşmesidir: geçersiz girdide `null` döner ve
     * çağıran eşe düşer. Bozuk parantez sessizce bir adres üretmemeli.
     */
    @Test
    fun `kanoniklestirme gecersiz girdide null doner`() {
        assertNull(hops1.canonical("ornek.test"))
        assertNull(hops1.canonical("[2001:db8::1"))
    }
}
