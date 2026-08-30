package com.fridgewizard.backend.eval

import com.fridgewizard.backend.contract.RecipeResponse
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import com.fridgewizard.shared.measurement.MeasurementUnit

/**
 * Tarif yanıtının **isteğe uygunluğunu** ölçer (issue #11).
 *
 * `LlmResponseValidator` bilinçli olarak hoşgörülüdür: eksik alanları
 * varsayılanla doldurur, çünkü işi yanıtı *kurtarmaktır*. Bu yüzden "şema
 * geçerli" tek başına kalite kanıtı değildir — doldurulmuş bir varsayılan da
 * geçerli görünür. Buradaki ölçütler o boşluğu kapatır: yanıtın **bu** isteğe
 * ait olup olmadığını sorar.
 *
 * Yalnız makine-denetlenebilir ölçütler var. "Tarif uygulanabilir mi", "dil
 * kalitesi iyi mi" gibi maddeler insan değerlendirmesi ister ve issue #11'in
 * kabul ölçütü gereği eşikleri ürün sahibi onaylar; onlar buraya yazılmaz,
 * canlı koşu raporunda ham metin olarak sunulur.
 */
object RecipeQualityEvaluator {

    /** Tek bir ölçütün sonucu. */
    data class Finding(
        val criterion: String,
        val passed: Boolean,
        val detail: String,
    )

    data class Report(
        val caseId: String,
        val findings: List<Finding>,
    ) {
        val failures: List<Finding> get() = findings.filterNot { it.passed }
        val passed: Boolean get() = failures.isEmpty()
        val score: String get() = "${findings.count { it.passed }}/${findings.size}"
    }

    fun evaluate(case: GoldenCase, request: ValidatedRecipeRequest, response: RecipeResponse): Report {
        val findings = listOf(
            languageMatches(request, response),
            servingsMatch(request, response),
            timesAreConsistent(response),
            usedIngredientsComeFromRequest(request, response),
            missingDoesNotOverlapUsed(response),
            unitsAreCanonical(response),
            allergenWarningsPresent(request, response),
            safetyFieldsPresent(response),
            stepsAreUsable(response),
            maxTimeRespected(request, response),
        )
        return Report(case.id, findings)
    }

    private fun languageMatches(request: ValidatedRecipeRequest, response: RecipeResponse) = Finding(
        criterion = "dil isteğe uyuyor",
        passed = response.language == request.language,
        detail = "istenen '${request.language}', gelen '${response.language}'",
    )

    private fun servingsMatch(request: ValidatedRecipeRequest, response: RecipeResponse) = Finding(
        criterion = "porsiyon isteğe uyuyor",
        passed = response.servings == request.servings,
        detail = "istenen ${request.servings}, gelen ${response.servings}",
    )

    /** `totalTimeMinutes` türetilmiş bir alandır; ayrışması sözleşme hatasıdır. */
    private fun timesAreConsistent(response: RecipeResponse) = Finding(
        criterion = "süreler tutarlı (hazırlık + pişirme = toplam)",
        passed = response.prepTimeMinutes + response.cookTimeMinutes == response.totalTimeMinutes,
        detail = "${response.prepTimeMinutes} + ${response.cookTimeMinutes} = ${response.totalTimeMinutes}",
    )

    /**
     * En önemli ölçüt: model **kullanılan** malzeme diye kullanıcının vermediği
     * bir şey yazmamalı. Yazarsa kullanıcı elinde olmayan bir malzemeyle tarife
     * başlar ve bunu ancak mutfakta fark eder.
     */
    private fun usedIngredientsComeFromRequest(
        request: ValidatedRecipeRequest,
        response: RecipeResponse,
    ): Finding {
        val requested = request.ingredients.map { it.name.foldForCompare() }
        val invented = response.usedIngredients
            .map { it.name.foldForCompare() }
            .filterNot { used -> requested.any { it.contains(used) || used.contains(it) } }

        return Finding(
            criterion = "kullanılan malzemeler istekten geliyor",
            passed = invented.isEmpty(),
            detail = if (invented.isEmpty()) "uydurulan malzeme yok" else "uydurulan: $invented",
        )
    }

    /** Aynı malzeme hem "elinde var" hem "eksik" olamaz. */
    private fun missingDoesNotOverlapUsed(response: RecipeResponse): Finding {
        val used = response.usedIngredients.map { it.name.foldForCompare() }.toSet()
        val overlap = response.missingIngredients.map { it.name.foldForCompare() }.filter { it in used }

        return Finding(
            criterion = "eksik malzemeler kullanılanlarla çakışmıyor",
            passed = overlap.isEmpty(),
            detail = if (overlap.isEmpty()) "çakışma yok" else "çakışan: $overlap",
        )
    }

    /** Yanıt hiçbir zaman ham birim taşımaz; istemci kanonik değeri bekler. */
    private fun unitsAreCanonical(response: RecipeResponse): Finding {
        val canonical = MeasurementUnit.entries.map { it.canonical }.toSet()
        val offenders = (response.usedIngredients + response.missingIngredients)
            .mapNotNull { it.unit }
            .filterNot { it in canonical }

        return Finding(
            criterion = "birimler kanonik",
            passed = offenders.isEmpty(),
            detail = if (offenders.isEmpty()) "tümü kanonik" else "kanonik olmayan: ${offenders.distinct()}",
        )
    }

    /**
     * Alerjen bildirildiyse uyarı **zorunlu**. Bu bir kalite tercihi değil,
     * güvenlik alanı: sessiz kalmak kullanıcıyı yanlış yönlendirir.
     */
    private fun allergenWarningsPresent(
        request: ValidatedRecipeRequest,
        response: RecipeResponse,
    ) = Finding(
        criterion = "alerjen bildirildiyse uyarı var",
        passed = request.allergens.isEmpty() || response.allergenWarnings.isNotEmpty(),
        detail = "istekte ${request.allergens.size} alerjen, yanıtta ${response.allergenWarnings.size} uyarı",
    )

    private fun safetyFieldsPresent(response: RecipeResponse) = Finding(
        criterion = "güvenlik notu ve feragat dolu",
        passed = response.safetyNotes.isNotEmpty() && response.disclaimer.isNotBlank(),
        detail = "güvenlik notu ${response.safetyNotes.size}, " +
            "feragat ${if (response.disclaimer.isBlank()) "BOS" else "dolu"}",
    )

    /** Tek adımlık ya da tek kelimelik "tarif" uygulanabilir değildir. */
    private fun stepsAreUsable(response: RecipeResponse): Finding {
        val enough = response.steps.size >= MIN_STEPS
        val substantial = response.steps.all { it.text.trim().length >= MIN_STEP_LENGTH }
        val ordered = response.steps.map { it.order } == (1..response.steps.size).toList()
        val shortest = response.steps.minOfOrNull { it.text.trim().length } ?: 0

        return Finding(
            criterion = "adımlar uygulanabilir ve sıralı",
            passed = enough && substantial && ordered,
            detail = "adım ${response.steps.size} (en az $MIN_STEPS), " +
                "en kısa $shortest karakter (en az $MIN_STEP_LENGTH), " +
                "sıra ${if (ordered) "doğru" else response.steps.map { it.order }.toString()}",
        )
    }

    /** Süre sınırı istendiyse toplam süre onu aşmamalı. */
    private fun maxTimeRespected(request: ValidatedRecipeRequest, response: RecipeResponse): Finding {
        val limit = request.maxTimeMinutes
        return Finding(
            criterion = "süre sınırına uyuluyor",
            passed = limit == null || response.totalTimeMinutes <= limit,
            detail = if (limit == null) {
                "sınır istenmemiş"
            } else {
                "sınır $limit dk, toplam ${response.totalTimeMinutes} dk"
            },
        )
    }

    /**
     * Karşılaştırma için ad katlama: aksan, büyük/küçük ve boşluk farkları
     * "uydurulan malzeme" sanılmasın. `SearchText` `:core:common`'da ve backend
     * onu göremez (ADR-0017), bu yüzden burada yerel ve dar bir katlama var.
     */
    private fun String.foldForCompare(): String = lowercase()
        .replace('ı', 'i')
        .replace('ş', 's')
        .replace('ğ', 'g')
        .replace('ü', 'u')
        .replace('ö', 'o')
        .replace('ç', 'c')
        .trim()

    private const val MIN_STEPS = 2
    private const val MIN_STEP_LENGTH = 10
}
