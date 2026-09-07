package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.ImportedRecipe

/**
 * Bir web bağlantısından tarif içe aktarır (issue #150, ADR-0023).
 *
 * Ayrıştırma **sunucuda** yapılıyor; bunun gerekçesi ADR-0023 Karar 1'de
 * ölçülmüş hâliyle duruyor: kota/kötüye kullanım koruması yalnız BFF'te var,
 * istemcide HTML ayrıştırıcı yok (eklemek APK'ya kütüphane + lisans satırı) ve
 * ayrıştırma kırılgan bir iş — istemcide olsaydı her düzeltme mağaza
 * güncellemesi hızında yayılırdı.
 *
 * Dönen [ImportedRecipe] **onaylanmış bir tarif değildir**: malzemeleri ham
 * dize, alanları eksik olabilir. Kaydedilmeden önce kullanıcının önizleme
 * adımından geçmesi gerekir.
 */
fun interface RecipeImportRepository {
    suspend fun import(url: String): AppResult<ImportedRecipe>
}
