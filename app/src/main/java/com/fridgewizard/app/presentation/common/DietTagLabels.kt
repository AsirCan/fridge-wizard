package com.fridgewizard.app.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.DietTags

/**
 * Kanonik diyet etiketini yerelleştirilmiş kullanıcı metnine çözer;
 * bilinmeyen (serbest) etiketler olduğu gibi gösterilir.
 */
@Composable
fun dietTagLabel(tag: String): String = when (tag) {
    DietTags.VEGETARIAN -> stringResource(R.string.diet_vegetarian)
    DietTags.VEGAN -> stringResource(R.string.diet_vegan)
    DietTags.GLUTEN_FREE -> stringResource(R.string.diet_gluten_free)
    DietTags.LACTOSE_FREE -> stringResource(R.string.diet_lactose_free)
    else -> tag
}
