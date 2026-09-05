package com.fridgewizard.app.presentation.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.GroceryAisle
import com.fridgewizard.app.core.model.ShoppingAisle

/**
 * Yerleşik reyonun yerelleştirilmiş başlığı (issue #151).
 *
 * Eşleme `when`, harita değil ve `else` dalı **yok**: yeni bir reyon
 * eklendiğinde Kotlin derleyicisi burayı kırar. Haritada olsaydı eksik reyon
 * çalışma zamanında sessizce başlıksız kalırdı — hem de yalnız o reyona düşen
 * bir kalem varken görünen bir kusur olarak.
 */
@StringRes
fun GroceryAisle.toLabelRes(): Int = when (this) {
    GroceryAisle.PRODUCE -> R.string.aisle_produce
    GroceryAisle.BAKERY -> R.string.aisle_bakery
    GroceryAisle.MEAT_FISH -> R.string.aisle_meat_fish
    GroceryAisle.DAIRY_DELI -> R.string.aisle_dairy_deli
    GroceryAisle.DRY_GOODS -> R.string.aisle_dry_goods
    GroceryAisle.SPICES_SAUCES -> R.string.aisle_spices_sauces
    GroceryAisle.OTHER -> R.string.aisle_other
}

/**
 * Reyonun ekranda görünecek adı (issue #154).
 *
 * Kullanıcı ad vermişse o kullanılır ve **çevrilmez** — verdiği adın dilini
 * seçen kullanıcının kendisidir; uygulama dili değişince "Sebze-Meyve"nin
 * İngilizceye çevrilmesi beklenmez. Ad verilmemişse yerleşik etiket
 * yerelleştirilir, yani dil değişince başlık da onunla değişir.
 *
 * İki alan da boşsa — kuramsal olarak yalnız bozuk bir satırda mümkün — reyon
 * "Diğer" adıyla görünür. Adsız bir başlık çizmek, kullanıcıya hiçbir şey
 * söylemeyen bir grup göstermek olurdu.
 */
@Composable
fun ShoppingAisle.displayName(): String =
    customName ?: stringResource((builtIn ?: GroceryAisle.OTHER).toLabelRes())
