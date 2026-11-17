package com.fridgewizard.backend.security

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Adres bazlı kotanın anahtarı olan **çağıran adresini** bulur (denetim
 * bulgusu K3, 17 Kas 2026).
 *
 * ## Kusur
 *
 * Kota `call.request.origin.remoteAddress` üzerinden uygulanıyordu ve
 * forwarded-header eklentisi kurulu değildi. O durumda `origin` doğrudan TCP
 * eşini verir. Cloud Run'da TCP eşi Google'ın ön ucudur: dünyadaki **bütün**
 * çağıranlar tek bir `ip:<ön uç>` kovasına düşüyordu ve dağıtımdaki sınır
 * 30 istek/dakika olduğu için dakikadaki 31. istek — kimden gelirse gelsin —
 * 429 alıyordu.
 *
 * ## Neden başlığa koşulsuz güvenilmiyor
 *
 * `X-Forwarded-For` istemcinin yazabildiği bir başlıktır. Önünde vekil olmayan
 * bir sunucu ona güvenirse saldırgan her istekte başka bir adres yazar ve
 * adres kotası tamamen anlamsızlaşır. Güvenilecek değer, **bizim** vekillerimizin
 * eklediği değerdir: her vekil, bağlantıyı aldığı adresi listenin **sonuna**
 * ekler. Önümüzde [trustedProxyHops] tane vekil varsa gerçek istemci sondan
 * o kadarıncı değerdir; ondan öncekiler istemcinin uydurabildiği değerlerdir.
 *
 * Değer yapılandırmadan gelir (`TRUSTED_PROXY_HOPS`); varsayılan `0`, yani
 * başlık **hiç okunmaz** ve doğrudan TCP eşi kullanılır — yerel geliştirme ve
 * testler için doğru, vekil arkasında yanlış. Cloud Run'ın doğrudan
 * `run.app` adresi tek vekildir: `1`.
 *
 * ## IPv6 neden /64'e indiriliyor
 *
 * Bir IPv6 abonesine genellikle bütün bir /64 verilir; tek bir cihaz o
 * aralıktan 2^64 farklı adres üretebilir. Tam adres anahtar olsaydı her istek
 * yeni bir kovaya düşer ve adres kotası yine anlamsızlaşırdı.
 *
 * ## Neden DNS'e gidilmiyor
 *
 * Başlıktaki değer istemciden geliyor; onu çözümlemeye kalkmak, her isteği
 * saldırganın seçtiği bir ad için DNS sorgusuna çevirirdi. Yalnız **sayısal**
 * adres kabul ediliyor; `InetAddress` yalnız iki nokta içeren (yani IPv6
 * sabiti olarak ayrıştırılan, ad çözümlemesine hiç girmeyen) değerlere
 * veriliyor.
 */
class ClientAddressResolver(
    private val trustedProxyHops: Int,
) {
    init {
        require(trustedProxyHops in 0..MAX_TRUSTED_PROXY_HOPS) {
            "TRUSTED_PROXY_HOPS 0..$MAX_TRUSTED_PROXY_HOPS aralığında olmalı (gelen: $trustedProxyHops)."
        }
    }

    /**
     * Kota anahtarında kullanılacak adres.
     *
     * @param peerAddress doğrudan TCP eşi (`call.request.local.remoteAddress`)
     * @param forwardedFor `X-Forwarded-For` başlıklarının **tüm** değerleri;
     *   başlık birden çok kez gelebilir ve sıraları korunarak birleştirilir
     */
    fun resolve(peerAddress: String, forwardedFor: List<String>): String {
        val peer = canonical(peerAddress) ?: peerAddress
        if (trustedProxyHops == 0) return peer

        val chain = forwardedFor
            .asSequence()
            .flatMap { it.splitToSequence(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        // Zincir vekil sayısından kısaysa istek bizim vekillerimizden
        // gelmemiştir (ya da başlık bozuktur); uydurulabilir bir değere
        // güvenmektense doğrudan eşe düşülür.
        val candidate = chain.getOrNull(chain.size - trustedProxyHops) ?: return peer
        return canonical(candidate) ?: peer
    }

    /**
     * Sayısal adresi kanonik anahtar biçimine çevirir; sayısal değilse `null`.
     *
     * IPv4 olduğu gibi kalır (`203.0.113.7`), IPv6 /64 önekine indirilir
     * (`2001:db8:1:2::/64`). IPv4'e eşlenmiş IPv6 (`::ffff:203.0.113.7`) IPv4
     * sayılır: aynı istemcinin iki yazımı iki ayrı kova olmamalı.
     */
    internal fun canonical(raw: String): String? {
        val value = stripPortAndBrackets(raw.trim()) ?: return null
        IPV4.matchEntire(value)?.let { match ->
            val octets = match.groupValues.drop(1).map { it.toInt() }
            return if (octets.all { it in 0..255 }) octets.joinToString(".") else null
        }
        // Yalnız IPv6 sabiti: iki nokta zorunlu ve izin verilen karakterler
        // dışında hiçbir şey yok. Bu koşul, `InetAddress`'in değeri bir ad
        // sanıp DNS'e gitmesini yapısal olarak imkânsız kılıyor.
        if (':' !in value || !IPV6_CHARS.matches(value)) return null
        // JDK yalnız onaltılık rakam ya da `:` ile başlayan değeri sabit olarak
        // ayrıştırır; `.` ile başlayan bir değer (`.::1`) o daldan kaçıp ad
        // çözümlemesine gider. Bağımsız denetimde bulundu.
        if (Character.digit(value[0], 16) == -1 && value[0] != ':') return null
        val address = try {
            InetAddress.getByName(value)
        } catch (_: UnknownHostException) {
            return null
        }
        return when (address) {
            is Inet4Address -> address.hostAddress
            is Inet6Address -> prefix64(address.address)
            else -> null
        }
    }

    /** `[2001:db8::1]:443`, `203.0.113.7:5000` gibi biçimlerden yalnız adresi bırakır. */
    private fun stripPortAndBrackets(value: String): String? {
        if (value.startsWith("[")) {
            val end = value.indexOf(']')
            if (end < 0) return null
            return value.substring(1, end)
        }
        IPV4_WITH_PORT.matchEntire(value)?.let { return it.groupValues[1] }
        return value
    }

    private fun prefix64(bytes: ByteArray): String {
        val groups = (0 until PREFIX_GROUPS).map { index ->
            val high = bytes[index * 2].toInt() and 0xFF
            val low = bytes[index * 2 + 1].toInt() and 0xFF
            Integer.toHexString((high shl 8) or low)
        }
        return groups.joinToString(":") + "::/64"
    }

    companion object {
        /** Önünde vekil olmayan sunucu: başlık okunmaz. Testlerin ve yerel geliştirmenin varsayılanı. */
        val DIRECT = ClientAddressResolver(trustedProxyHops = 0)

        /** Bundan fazla vekil zinciri gerçekçi değil; yanlış yazılmış bir değer olması daha olası. */
        const val MAX_TRUSTED_PROXY_HOPS = 5

        const val FORWARDED_FOR_HEADER = "X-Forwarded-For"

        private const val PREFIX_GROUPS = 4
        private val IPV4 = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})""")
        private val IPV4_WITH_PORT = Regex("""(\d{1,3}(?:\.\d{1,3}){3}):\d{1,5}""")
        private val IPV6_CHARS = Regex("""[0-9A-Fa-f:.]{2,45}""")
    }
}
