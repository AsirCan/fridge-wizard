package com.fridgewizard.app.core.model

/**
 * Market reyonu (issue #151).
 *
 * Alışveriş listesi eklenme sırasına göre tek düze bir liste olarak
 * gösterildiğinde kullanıcı markette reyonlar arasında ileri geri dolaşmak
 * zorunda kalıyordu. Kalemler reyona göre gruplandığında liste, mağazada
 * yürünen sıraya yaklaşır.
 *
 * **Sabit listeleme sırası budur — `entries` sırası ekranda göründükleri
 * sıradır.** Alfabetik değil, tipik bir market yerleşimine göre: girişte manav
 * ve fırın, ardından soğuk reyonlar, sonra raflar. Sıra alfabetik olsaydı
 * özelliğin tek amacı olan "yürüme sırası" kaybolurdu.
 *
 * [OTHER] her zaman **sonda** durur: eşleşmeyen kalemlerin listesidir ve
 * kullanıcı için "kalanlar" anlamına gelir; araya karışması listenin
 * okunabilirliğini bozardı.
 */
enum class GroceryAisle {
    PRODUCE,
    BAKERY,
    MEAT_FISH,
    DAIRY_DELI,
    DRY_GOODS,
    SPICES_SAUCES,
    OTHER,
}
