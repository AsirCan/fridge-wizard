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
    DietTags.PESCATARIAN -> stringResource(R.string.diet_pescatarian)
    DietTags.FLEXITARIAN -> stringResource(R.string.diet_flexitarian)
    DietTags.OVO_VEGETARIAN -> stringResource(R.string.diet_ovo_vegetarian)
    DietTags.LACTO_VEGETARIAN -> stringResource(R.string.diet_lacto_vegetarian)
    DietTags.GLUTEN_FREE -> stringResource(R.string.diet_gluten_free)
    DietTags.LACTOSE_FREE -> stringResource(R.string.diet_lactose_free)
    DietTags.LOW_CARB -> stringResource(R.string.diet_low_carb)
    DietTags.LOW_FAT -> stringResource(R.string.diet_low_fat)
    DietTags.LOW_SODIUM -> stringResource(R.string.diet_low_sodium)
    DietTags.SUGAR_FREE -> stringResource(R.string.diet_sugar_free)
    DietTags.LOW_CALORIE -> stringResource(R.string.diet_low_calorie)
    DietTags.KETO -> stringResource(R.string.diet_keto)
    DietTags.PALEO -> stringResource(R.string.diet_paleo)
    DietTags.WHOLE30 -> stringResource(R.string.diet_whole30)
    DietTags.DASH -> stringResource(R.string.diet_dash)
    DietTags.MEDITERRANEAN_DIET -> stringResource(R.string.diet_mediterranean_diet)
    DietTags.LOW_FODMAP -> stringResource(R.string.diet_low_fodmap)
    DietTags.HALAL -> stringResource(R.string.diet_halal)
    DietTags.KOSHER -> stringResource(R.string.diet_kosher)
    DietTags.RAW_FOOD -> stringResource(R.string.diet_raw_food)
    DietTags.MACROBIOTIC -> stringResource(R.string.diet_macrobiotic)
    DietTags.FRUITARIAN -> stringResource(R.string.diet_fruitarian)
    else -> tag
}

/**
 * Diyet kategori anahtarını yerelleştirilmiş başlık metnine çözer.
 * [DietTags.Group.categoryKey] değerleri bu fonksiyonla çözülür.
 */
@Composable
fun dietCategoryLabel(categoryKey: String): String = when (categoryKey) {
    "nutrition_style" -> stringResource(R.string.diet_category_nutrition_style)
    "restriction" -> stringResource(R.string.diet_category_restriction)
    "popular_diet" -> stringResource(R.string.diet_category_popular_diet)
    "religious_cultural" -> stringResource(R.string.diet_category_religious_cultural)
    "other" -> stringResource(R.string.diet_category_other)
    else -> categoryKey
}
