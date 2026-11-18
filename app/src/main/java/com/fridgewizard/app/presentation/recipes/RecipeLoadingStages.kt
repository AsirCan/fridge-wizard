package com.fridgewizard.app.presentation.recipes

/**
 * Bekleme ekranının aşama modeli (issue #201).
 *
 * **Dürüstlük kuralı:** aşama durumları zamandan değil, gerçekleşmiş olaylardan
 * türetilir. Yüzde ve geri sayım hiçbir yerde yoktur; yalnız yapılmakta olan işin
 * adı gösterilir. Bu dosya bilerek saf (Android bağımsız) tutuldu ki kural unit
 * testle kanıtlanabilsin.
 */

/** İsteğin hangi gerçek olaya kadar ilerlediği. */
enum class LoadingPhase {
    /** Girdi okunuyor; istek henüz sunucuya gönderilmedi. */
    Preparing,

    /** İstek, tüm girdileriyle gönderildi; yanıt bekleniyor. */
    RequestSent,
}

/**
 * Kullanıcının isteğe giren **gerçek** girdisinin özeti. Alanlar boşsa ilgili
 * satır hiç üretilmez; uydurma satır yoktur.
 */
data class LoadingInputSummary(
    val ingredientCount: Int = 0,
    val allergens: List<String> = emptyList(),
    val cuisine: String? = null,
)

enum class LoadingStageStatus { Done, Active, Pending }

/** Aşamanın ne olduğu; metin UI katmanında yerelleştirilir. */
sealed interface LoadingStageKind {
    data class IngredientsRead(val count: Int) : LoadingStageKind
    data class AllergenFilter(val allergens: List<String>) : LoadingStageKind
    data class Cuisine(val cuisine: String) : LoadingStageKind
    data object WritingRecipe : LoadingStageKind
    data object FinalCheck : LoadingStageKind
}

data class LoadingStage(
    val kind: LoadingStageKind,
    val status: LoadingStageStatus,
)

/**
 * Girdi ve gerçek aşamadan, ekranda gösterilecek aşama listesini üretir.
 *
 * - Girdi-türevli satırlar yalnız istek gönderilince [LoadingStageStatus.Done] olur.
 *   Öncesinde ilk satır etkin, kalanlar bekleyendir.
 * - "Tarif yazılıyor" yalnız istek gönderildikten sonra etkindir; yanıt gelene
 *   kadar etkin kalır (yanıt gelince bu liste artık çizilmez).
 * - "Son kontrol" bekleme boyunca **her zaman** bekleyendir: yanıt gelmeden
 *   tamamlandı işaretlenmesi, gerçekleşmemiş işi gerçekleşmiş göstermek olurdu.
 */
fun buildLoadingStages(input: LoadingInputSummary, phase: LoadingPhase): List<LoadingStage> {
    val inputKinds = buildList<LoadingStageKind> {
        if (input.ingredientCount > 0) add(LoadingStageKind.IngredientsRead(input.ingredientCount))
        if (input.allergens.isNotEmpty()) add(LoadingStageKind.AllergenFilter(input.allergens))
        val cuisine = input.cuisine
        if (!cuisine.isNullOrBlank()) add(LoadingStageKind.Cuisine(cuisine))
    }
    val sent = phase == LoadingPhase.RequestSent

    val inputStages = inputKinds.mapIndexed { index, kind ->
        val status = when {
            sent -> LoadingStageStatus.Done
            index == 0 -> LoadingStageStatus.Active
            else -> LoadingStageStatus.Pending
        }
        LoadingStage(kind, status)
    }
    return inputStages + listOf(
        LoadingStage(
            kind = LoadingStageKind.WritingRecipe,
            status = if (sent) LoadingStageStatus.Active else LoadingStageStatus.Pending,
        ),
        LoadingStage(kind = LoadingStageKind.FinalCheck, status = LoadingStageStatus.Pending),
    )
}

/** Uzama notunun görüneceği eşik (sanal zamanda test edilir). */
const val TAKING_LONG_THRESHOLD_MILLIS = 20_000L
