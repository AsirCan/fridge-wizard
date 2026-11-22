package com.fridgewizard.app.testing

import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.domain.repository.RecipeReportRepository
import com.fridgewizard.shared.contract.ReportReason

/**
 * Bellek içi sahte bildirim deposu (issue #235): çağrıları sırayla kaydeder
 * ve isteğe bağlı asenkron bekleme veya hata senaryoları üretir.
 */
class FakeRecipeReportRepository : RecipeReportRepository {

    data class RecordedReport(
        val recipe: Recipe,
        val reason: ReportReason,
        val comment: String?,
    )

    val calls = mutableListOf<RecordedReport>()

    var nextResult: suspend (RecordedReport) -> AppResult<String> = {
        AppResult.success("rpt-test-1")
    }

    override suspend fun report(
        recipe: Recipe,
        reason: ReportReason,
        comment: String?,
    ): AppResult<String> {
        val call = RecordedReport(recipe = recipe, reason = reason, comment = comment)
        calls += call
        return nextResult(call)
    }
}
