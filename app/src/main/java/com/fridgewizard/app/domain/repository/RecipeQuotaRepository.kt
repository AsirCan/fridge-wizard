package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.domain.model.RecipeQuota
import kotlinx.coroutines.flow.Flow

/**
 * Kullanıcının tarif üretim kotası (issue #204).
 *
 * Gerçek uygulama #107 ile gelecek; o gelene kadar
 * [com.fridgewizard.app.data.repository.UnavailableRecipeQuotaRepository] bağlanır.
 */
interface RecipeQuotaRepository {

    /**
     * Anlık kota; `null` = kota bilgisi yok (#107 gelmedi ya da anonim
     * kullanıcı). `null`, "kota sıfır" anlamına **gelmez**: gösterge gizlenir,
     * kullanıcıya dolu kota izlenimi verilmez.
     */
    val quota: Flow<RecipeQuota?>
}
