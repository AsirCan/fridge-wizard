package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.shared.contract.ReportReason

/**
 * Yapay zekâ ile üretilen bir tarifi sunucuya bildirir (issue #235, ADR-0025).
 *
 * **Gizlilik sınırı:** yalnızca bildirilen AI tarif metni ([recipe]), bildirim
 * nedeni ([reason]) ve isteğe bağlı kısa açıklama ([comment]) alınır. Kullanıcının
 * buzdolabı malzeme girdisi, alerjen profili, diyet tercihleri ve kimliği bu
 * arayüzden hiç geçmez.
 */
fun interface RecipeReportRepository {
    /** Başarıda sunucunun ürettiği anonim `reportId` değerini döndürür. */
    suspend fun report(
        recipe: Recipe,
        reason: ReportReason,
        comment: String?,
    ): AppResult<String>
}
