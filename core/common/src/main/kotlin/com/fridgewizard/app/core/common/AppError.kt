package com.fridgewizard.app.core.common

import com.fridgewizard.shared.contract.ValidationCode

/**
 * Uygulama genelindeki ortak hata modeli (ROADMAP 8 / 2.1).
 * Katmanlar arasında istisna fırlatmak yerine bu tip taşınır;
 * kullanıcıya gösterilecek metin eşlemesi sunum katmanında yapılır.
 */
sealed interface AppError {

    /** Alan doğrulama hatası; [code] API kontratındaki hata kodlarıyla birebir eşleşir. */
    data class Validation(val code: ValidationCode) : AppError

    data object Network : AppError

    /**
     * TLS oturumu doğrulanamadı: sertifika pini tutmadı, konak adı eşleşmedi
     * ya da el sıkışma tamamlanamadı (issue #37, ADR-0016).
     *
     * [Network]'ten ayrı tutulur çünkü sebebi de çözümü de farklıdır:
     * "internet yok" değil, "bu bağlantıya güvenilmiyor". Ayrım ayrıca
     * gözlemlenebilirlik için gerekli — MITM girişimi ile sertifika rotasyon
     * kazasını çevrimdışılık gürültüsünün içinde ayırt etmek mümkün olmazdı.
     */
    data object InsecureConnection : AppError

    data object Timeout : AppError

    /** Sunucu 429 döndürdü; [retryAfterSeconds] varsa kullanıcıya geri sayım gösterilebilir. */
    data class RateLimited(val retryAfterSeconds: Int?) : AppError

    /**
     * Servis genelindeki günlük model çağrısı tavanı doldu (429
     * `SERVICE_CAPACITY_EXHAUSTED` — issue #232).
     *
     * [RateLimited]'tan ayrıdır çünkü sınır çağıranın kendi hızıyla ilgili
     * değildir ve kısa bir `Retry-After` beklemesiyle açılmaz. İstemci otomatik
     * yeniden deneme yapmaz ve kullanıcıyı suçlamayan ayrı bir mesaj gösterir.
     */
    data object ServiceCapacityExhausted : AppError

    data object Unauthorized : AppError

    /** Şemaya uymayan/bozuk sunucu yanıtı (ROADMAP 10.4). */
    data object InvalidResponse : AppError

    /**
     * Gönderilen istek gövdesi sunucunun kabul ettiği boyut sınırını aştı
     * (413 `PAYLOAD_TOO_LARGE`, issue #235).
     */
    data object PayloadTooLarge : AppError

    /**
     * Sunucu isteği içerik güvenliği nedeniyle reddetti (422 CONTENT_BLOCKED —
     * issue #10): gıda dışı/zararlı istek veya model safety reddi. Kullanıcıya
     * kontrollü, yerelleştirilmiş metin gösterilir; ham sunucu/model metni
     * hiçbir zaman UI'a taşınmaz.
     */
    data object ContentBlocked : AppError

    /** Cihazdaki görsel açılamadı/çözümlenemedi; kullanıcı farklı görsel seçmeli. */
    data object ImageUnreadable : AppError

    /**
     * Tanıma çalıştı ama görselde yiyecek yok (issue #3, sunucu `outcome`
     * alanı `no-food`).
     *
     * [ImageUnreadable]'dan ayrı: görsel gayet okunabilir, içinde yiyecek yok.
     * Kullanıcıya "farklı bir fotoğraf seç" demek yerine "bu fotoğrafta yiyecek
     * göremedim" demek gerekiyor; ikisi farklı eylem öneriyor.
     */
    data object NoFoodInImage : AppError

    /**
     * Görselde yiyecek var ama ayırt edilemedi: bulanık, karanlık ya da çok
     * uzak (sunucu `outcome` alanı `unclear`).
     *
     * Boş bir listeyi hata göstermeden sunmak, kullanıcıya "buzdolabın boş"
     * demek olurdu; oysa sorun fotoğrafta.
     */
    data object RecognitionUnclear : AppError

    /** Cihazda kamera donanımı yok veya erişilemiyor (issue #4). */
    data object CameraUnavailable : AppError

    /**
     * Bağlantı açıldı ve okundu ama sayfada `schema.org/Recipe` yapılandırılmış
     * verisi yok (422 `NO_RECIPE_FOUND` — issue #150, ADR-0023).
     *
     * [Validation]'dan ayrı tutuluyor çünkü **kullanıcı bir şeyi yanlış
     * yapmadı**: adres geçerli, sayfa açıldı, yalnız o sayfa tarifini makine
     * okunur biçimde yayımlamıyor. Doğrulama hatası gibi sunmak kullanıcıya
     * düzeltebileceği bir şey varmış izlenimi verirdi; oysa yapabileceği tek
     * şey başka bir site denemek.
     *
     * [ContentBlocked]'dan da ayrı, aynı HTTP durumunu paylaşsalar bile: biri
     * "bu içeriği işlemeyi reddediyoruz", diğeri "bu sayfada işlenecek bir şey
     * bulamadık".
     */
    data object NoRecipeAtLink : AppError

    /**
     * Site isteği **reddetti** (issue #150).
     *
     * [NoRecipeAtLink]'ten ayrı olması şart ve fark kullanıcı için gerçek:
     * orada sayfa okundu ve içinde tarif yoktu, burada sayfa **hiç
     * okunmadı**. İkisini aynı mesaja toplamak, çalışan bir tarif sayfasını
     * kullanıcının gözünde kusurlu göstermek olurdu.
     */
    data object ImportRefusedBySite : AppError

    /** Adres çalışıyor ama sayfa yok: bağlantı ölü ya da yanlış (issue #150). */
    data object ImportPageNotFound : AppError

    /** Site hata döndürdü; büyük olasılıkla geçici (issue #150). */
    data object ImportSiteError : AppError

    /**
     * İstemci sürümü sunucunun kabul ettiği taban sürümün altında (426
     * `UPGRADE_REQUIRED` — issue #237).
     *
     * Kimlik doğrulama ve kotadan önce gelir; otomatik yeniden deneme yapılmaz
     * ve kullanıcıya güncelleme ekranı gösterilir. Kayıtlı tarifler, alışveriş
     * listesi, kiler ve pişirme modu gibi çevrimdışı özellikler çalışmaya devam
     * eder.
     */
    data object UpdateRequired : AppError

    /**
     * Sunucu tarafındaki kill switch nedeniyle özellik geçici olarak kapatıldı
     * (503 `FEATURE_DISABLED` — issue #237).
     *
     * `Retry-After` taşımaz ve otomatik yeniden deneme yapılmaz; kullanıcıya
     * çevrimdışı özelliklerin çalışmaya devam ettiği bildirilir.
     */
    data object FeatureTemporarilyUnavailable : AppError

    data class Unknown(val cause: Throwable? = null) : AppError
}
