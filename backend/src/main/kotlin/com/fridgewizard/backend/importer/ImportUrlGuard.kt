package com.fridgewizard.backend.importer

import java.net.InetAddress
import java.net.URI

/**
 * İçe aktarılacak adresi güvenlik açısından denetler (issue #150,
 * ADR-0023 Karar 2).
 *
 * BFF'in rastgele URL indirmesi, iç ağa açılan bir kapıdır: istemciden gelen
 * `http://169.254.169.254/` (bulut meta veri servisi) ya da
 * `http://10.0.0.5:8080/` gibi bir adres, sunucuyu saldırganın tarayıcısına
 * çevirir. Bu sınıfın tamamı o kapıyı kapatmak için var.
 *
 * ## Neden kendi tipinde
 *
 * ADR-0023 Karar 2 bunu şart koşuyor: korumalar `Routing.kt` içinde bir `if`
 * yığını olsaydı bir tanesinin atlanması **tek satırlık** bir değişiklik olurdu
 * ve kod incelemesinde kolayca gözden kaçardı. Burada her kuralın kendi testi
 * var.
 *
 * ## Neden ad kontrolü yetmez
 *
 * `localhost` ya da `10.0.0.1` yazımlarını reddetmek işe yaramaz: saldırgan
 * kendi alan adını 127.0.0.1'e çözdürebilir (DNS rebinding'in basit hâli).
 * Bu yüzden kontrol **çözünen IP adresleri üzerinde** yapılıyor, ad üzerinde
 * değil.
 *
 * ## Bilinen sınır
 *
 * Çözümleme ile isteğin kendisi arasında adres değişebilir (TOCTOU / DNS
 * rebinding). Tam koruma, çözünen IP'ye doğrudan bağlanıp `Host` başlığını elle
 * vermeyi gerektirir; bugünkü istemci bunu kolay yapmıyor. Kalan risk şu an
 * kabul ediliyor ve **yazılı**: uç nokta yalnız sayfa metnini okuyup atıyor,
 * yanıtı çağırana ham hâliyle iletmiyor — yani bir iç servise ulaşılsa bile
 * içeriği dışarı sızmıyor, yalnız `schema.org/Recipe` alanları çıkarılıyor.
 */
class ImportUrlGuard(
    /**
     * DNS çözümleme. Testte değiştirilebilir olması şart: gerçek çözümlemeye
     * bağlı bir test, ağ olmadan koşamaz ve kuralları değil ortamı ölçerdi.
     */
    private val resolve: (String) -> List<InetAddress> = { host ->
        InetAddress.getAllByName(host).toList()
    },
) {

    /**
     * Adres kabul edilebilirse ayrıştırılmış hâlini döndürür, değilse `null`.
     *
     * Reddin gerekçesi **dönmüyor**: çağıran tek bir hata kodu üretiyor
     * (`INVALID_IMPORT_URL`). Hangi kuralın ısırdığını dışarı söylemek, iç ağ
     * hakkında tarayıcı geri bildirimi vermek olurdu.
     */
    fun accept(rawUrl: String): URI? {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null

        // Şema: yalnız https. Cleartext bir sayfa hem araya girmeye açık hem de
        // `http://` üzerinden iç servisler çok daha yaygın.
        if (!uri.scheme.equals("https", ignoreCase = true)) return null

        // Port: yalnız varsayılan. Açık bir port numarası, iç ağda servis
        // taramanın en kolay yoludur (`https://ic-servis:8443/`).
        if (uri.port != -1 && uri.port != HTTPS_PORT) return null

        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        // Kullanıcı bilgisi (`https://kullanici@konak/`) bazı ayrıştırıcıları
        // konak konusunda yanıltır; burada hiç gerekmiyor.
        if (uri.userInfo != null) return null

        val addresses = runCatching { resolve(host) }.getOrNull().orEmpty()
        if (addresses.isEmpty()) return null

        // **Hepsi** genel olmalı, biri değil: bir ad hem genel hem özel adrese
        // çözülebilir ve istemci hangisine bağlanacağını seçmez.
        if (addresses.any { !it.isPubliclyRoutable() }) return null

        return uri
    }

    /**
     * Adres genel internete mi ait.
     *
     * Liste reddetme varsayılanıyla yazıldı: tanınmayan bir aralık geldiğinde
     * "genel" saymak, yeni bir adres sınıfı çıktığında sessizce açılan bir kapı
     * demek olurdu — ama JDK'nın sorguları bilinen tüm özel sınıfları kapsıyor
     * ve benzersiz-yerel IPv6 (`fc00::/7`) elle ekleniyor, çünkü JDK'da onun
     * doğrudan karşılığı yok.
     */
    private fun InetAddress.isPubliclyRoutable(): Boolean = !(
        isAnyLocalAddress ||
            isLoopbackAddress ||
            isLinkLocalAddress ||
            isSiteLocalAddress ||
            isMulticastAddress ||
            isUniqueLocalIpv6()
        )

    /** `fc00::/7` — JDK'da doğrudan sorgusu yok. */
    private fun InetAddress.isUniqueLocalIpv6(): Boolean {
        val bytes = address
        return bytes.size == IPV6_BYTES && (bytes[0].toInt() and 0xFE) == 0xFC
    }

    private companion object {
        const val HTTPS_PORT = 443
        const val IPV6_BYTES = 16
    }
}
