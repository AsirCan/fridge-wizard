package com.fridgewizard.app.presentation.common

import androidx.annotation.StringRes
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.GroceryAisle

/**
 * Reyonun yerelleştirilmiş başlığı (issue #151).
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
