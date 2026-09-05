package com.fridgewizard.app.core.model

/**
 * Kullanıcının yönettiği reyon (issue #154).
 *
 * #151'de reyon sabit bir enum'du ve sırası koda gömülüydü. Sıra "tipik bir
 * market yerleşimi" varsayımına dayanıyordu; oysa özelliğin tüm vaadi listenin
 * **kullanıcının gittiği** markete benzemesi. Reyon burada kullanıcı verisine
 * dönüyor: sıralanabilir, yeniden adlandırılabilir, yenisi eklenebilir.
 *
 * ## Kimlik ile görünen ad neden ayrı
 *
 * [builtIn] reyonun **kimliğidir**, [customName] ise yalnız görünen addır.
 * Ayrım şart: [GroceryAisleClassifier] enum döndürür ve kullanıcı "Manav"ı
 * "Sebze-Meyve" yapınca o bağın kopmaması gerekir. Ad kimliğin kendisi olsaydı
 * yeniden adlandırma sınıflandırmayı sessizce bozardı — kullanıcı da bunu
 * ancak listesi bozulduğunda fark ederdi.
 *
 * ## Yerleşik reyonun kimliği enum adının kendisidir
 *
 * [id], yerleşik reyonlarda [GroceryAisle.name] ile **birebir aynıdır**.
 * Bu bilinçli bir seçim: `shopping_list_items.aisleOverride` sütunu #151'de
 * enum adı saklıyordu ve bu eşitlik sayesinde sütunun anlamı "enum adı"ndan
 * "reyon kimliği"ne genişlerken **tek satır veri göçü gerekmiyor**. Kullanıcının
 * eklediği reyonlar UUID alır; UUID hiçbir zaman bir enum adına benzemez, yani
 * çakışma imkânsız.
 */
data class ShoppingAisle(
    val id: String,
    /** Yerleşik reyonsa hangisi; kullanıcının eklediği reyonlarda `null`. */
    val builtIn: GroceryAisle?,
    /** Kullanıcının verdiği ad; `null` ise yerleşik reyonun yerelleştirilmiş adı kullanılır. */
    val customName: String?,
    val ordering: Int,
) {
    /** Yerleşik reyonlar silinemez: sınıflandırıcının çıktısı onlara bağlı. */
    val isBuiltIn: Boolean get() = builtIn != null

    /**
     * "Diğer" eşleşmeyen her kalemin düştüğü kovadır; her zaman **sonda** durur
     * ve sürüklenemez. Araya karışması, listenin sonundaki "kalanlar" anlamını
     * bozardı.
     */
    val isCatchAll: Boolean get() = builtIn == GroceryAisle.OTHER

    /** Silinebilir mi: yalnız kullanıcının eklediği reyonlar. */
    val isDeletable: Boolean get() = !isBuiltIn

    /** Sırası değiştirilebilir mi. */
    val isMovable: Boolean get() = !isCatchAll

    /**
     * "Varsayılan adı kullan" eylemi sunulmalı mı.
     *
     * Yalnız **yerleşik ve yeniden adlandırılmış** reyonda anlamlı: kullanıcının
     * eklediği reyonun dönülecek bir varsayılanı yoktur, adı zaten varsayılan
     * olanda ise düğme hiçbir şey yapmaz.
     *
     * Kural modelde, ekranda değil — çünkü ekranda **doğrulanamıyor**:
     * adlandırma diyaloğu bir metin alanı taşıyor ve `AlertDialog` + metin
     * alanı bileşimi Robolectric üstünde hiçbir zaman boşa düşmüyor (ölçüldü,
     * bkz. TEST_LOG 5 Eylül 2026). Kararı buraya taşımak onu saf bir birim
     * testine açıyor; ekran yalnız bu bayrağı okuyor.
     */
    val canResetName: Boolean get() = isBuiltIn && customName != null

    companion object {
        /** Kullanıcının eklediği reyon kimliklerinin ön eki (enum adlarından ayırır). */
        const val CUSTOM_ID_PREFIX = "custom-"

        /**
         * Yerleşik reyonların ilk kurulum hâli: enum bildirim sırası,
         * kullanıcı adı yok.
         */
        fun defaults(): List<ShoppingAisle> = GroceryAisle.entries.mapIndexed { index, aisle ->
            ShoppingAisle(
                id = aisle.name,
                builtIn = aisle,
                customName = null,
                ordering = index,
            )
        }
    }
}

/**
 * Ekranda görünecek sıra.
 *
 * [ShoppingAisle.isCatchAll] her koşulda sona itilir — `ordering` ne olursa
 * olsun. Sıralamayı yalnız `ordering`'e bırakmak, "Diğer"in yerinin veriye
 * bağlı olması demekti; bozuk ya da elle düzenlenmiş bir sıra onu araya
 * sokabilirdi. Kural burada, tek yerde duruyor.
 */
fun List<ShoppingAisle>.inDisplayOrder(): List<ShoppingAisle> =
    sortedWith(compareBy({ it.isCatchAll }, { it.ordering }, { it.id }))
