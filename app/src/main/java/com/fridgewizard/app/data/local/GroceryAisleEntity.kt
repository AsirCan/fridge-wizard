package com.fridgewizard.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Kullanıcının yönettiği reyonun Room satırı (issue #154).
 *
 * [id] yerleşik reyonlarda `GroceryAisle` enum adının **aynısıdır**; kullanıcı
 * eklediklerinde `custom-<uuid>`. Bu eşitlik sayesinde #151'de yazılmış
 * `shopping_list_items.aisleOverride` değerleri hiçbir dönüşüm olmadan geçerli
 * kaldı (bkz. `ShoppingAisle`).
 *
 * [customName] `null` ise ad yerelleştirilmiş yerleşik etiketten gelir —
 * yani kullanıcı adı değiştirmediği sürece uygulama dili değiştiğinde reyon
 * adı da onunla birlikte değişir. Kullanıcı bir kez ad verdiğinde o ad sabittir
 * ve çevrilmez; verdiği adın dilini seçen kullanıcının kendisidir.
 */
@Entity(tableName = "grocery_aisles")
data class GroceryAisleEntity(
    @PrimaryKey val id: String,
    val customName: String?,
    val ordering: Int,
)
