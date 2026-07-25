package com.fridgewizard.app.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.Cuisines

/**
 * Kanonik mutfak kimliğini yerelleştirilmiş kullanıcı metnine çözer (issue #23);
 * bilinmeyen (serbest/backend üretimi) değerler olduğu gibi gösterilir. Böylece
 * hem tercih rozeti hem backend'in ürettiği mutfak adı doğru görünür.
 */
@Composable
fun cuisineLabel(cuisine: String): String = when (cuisine) {
    Cuisines.TURKISH -> stringResource(R.string.cuisine_turkish)
    Cuisines.MEDITERRANEAN -> stringResource(R.string.cuisine_mediterranean)
    Cuisines.ITALIAN -> stringResource(R.string.cuisine_italian)
    Cuisines.ASIAN -> stringResource(R.string.cuisine_asian)
    Cuisines.MEXICAN -> stringResource(R.string.cuisine_mexican)
    else -> cuisine
}
