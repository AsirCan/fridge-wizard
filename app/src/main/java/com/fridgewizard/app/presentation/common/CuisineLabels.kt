package com.fridgewizard.app.presentation.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Cuisines

/**
 * Kanonik mutfak kimliğini yerelleştirilmiş kullanıcı metnine çözer (issue #23);
 * bilinmeyen (serbest/backend üretimi) değerler olduğu gibi gösterilir. Böylece
 * hem tercih rozeti hem backend'in ürettiği mutfak adı doğru görünür.
 */
@Composable
fun cuisineLabel(cuisine: String): String =
    cuisineLabelRes(cuisine)?.let { stringResource(it) } ?: cuisine

/**
 * Kanonik mutfak kimliğini string kaynağına eşler; bilinmeyen değerlerde `null`
 * döner. Compose dışından (ör. paylaşım kartı bitmap üretimi) de kullanılabilir.
 */
@StringRes
fun cuisineLabelRes(cuisine: String): Int? = when (cuisine) {
    // Türkiye & Yakın
    Cuisines.TURKISH -> R.string.cuisine_turkish
    Cuisines.OTTOMAN -> R.string.cuisine_ottoman
    Cuisines.AEGEAN -> R.string.cuisine_aegean
    Cuisines.BLACK_SEA -> R.string.cuisine_black_sea
    Cuisines.SOUTHEASTERN -> R.string.cuisine_southeastern
    // Akdeniz & Güney Avrupa
    Cuisines.MEDITERRANEAN -> R.string.cuisine_mediterranean
    Cuisines.GREEK -> R.string.cuisine_greek
    Cuisines.ITALIAN -> R.string.cuisine_italian
    Cuisines.SPANISH -> R.string.cuisine_spanish
    Cuisines.FRENCH -> R.string.cuisine_french
    Cuisines.PORTUGUESE -> R.string.cuisine_portuguese
    // Ortadoğu & Kuzey Afrika
    Cuisines.LEBANESE -> R.string.cuisine_lebanese
    Cuisines.PERSIAN -> R.string.cuisine_persian
    Cuisines.ARAB -> R.string.cuisine_arab
    Cuisines.MOROCCAN -> R.string.cuisine_moroccan
    Cuisines.EGYPTIAN -> R.string.cuisine_egyptian
    Cuisines.ISRAELI -> R.string.cuisine_israeli
    // Güney Asya
    Cuisines.INDIAN -> R.string.cuisine_indian
    Cuisines.PAKISTANI -> R.string.cuisine_pakistani
    Cuisines.SRI_LANKAN -> R.string.cuisine_sri_lankan
    Cuisines.NEPALI -> R.string.cuisine_nepali
    // Doğu Asya
    Cuisines.CHINESE -> R.string.cuisine_chinese
    Cuisines.JAPANESE -> R.string.cuisine_japanese
    Cuisines.KOREAN -> R.string.cuisine_korean
    Cuisines.TAIWANESE -> R.string.cuisine_taiwanese
    // Güneydoğu Asya
    Cuisines.THAI -> R.string.cuisine_thai
    Cuisines.VIETNAMESE -> R.string.cuisine_vietnamese
    Cuisines.INDONESIAN -> R.string.cuisine_indonesian
    Cuisines.MALAYSIAN -> R.string.cuisine_malaysian
    Cuisines.FILIPINO -> R.string.cuisine_filipino
    // Avrupa
    Cuisines.GERMAN -> R.string.cuisine_german
    Cuisines.BRITISH -> R.string.cuisine_british
    Cuisines.HUNGARIAN -> R.string.cuisine_hungarian
    Cuisines.RUSSIAN -> R.string.cuisine_russian
    Cuisines.POLISH -> R.string.cuisine_polish
    Cuisines.SCANDINAVIAN -> R.string.cuisine_scandinavian
    // Amerika
    Cuisines.AMERICAN -> R.string.cuisine_american
    Cuisines.MEXICAN -> R.string.cuisine_mexican
    Cuisines.BRAZILIAN -> R.string.cuisine_brazilian
    Cuisines.ARGENTINIAN -> R.string.cuisine_argentinian
    Cuisines.PERUVIAN -> R.string.cuisine_peruvian
    Cuisines.CARIBBEAN -> R.string.cuisine_caribbean
    // Afrika
    Cuisines.ETHIOPIAN -> R.string.cuisine_ethiopian
    Cuisines.NIGERIAN -> R.string.cuisine_nigerian
    Cuisines.SOUTH_AFRICAN -> R.string.cuisine_south_african
    else -> null
}

/**
 * Mutfak bölge anahtarını yerelleştirilmiş başlık metnine çözer.
 * [Cuisines.Group.regionKey] değerleri bu fonksiyonla çözülür.
 */
@Composable
fun cuisineRegionLabel(regionKey: String): String = when (regionKey) {
    "turkey_nearby" -> stringResource(R.string.cuisine_region_turkey_nearby)
    "mediterranean_south_europe" -> stringResource(R.string.cuisine_region_mediterranean_south_europe)
    "middle_east_north_africa" -> stringResource(R.string.cuisine_region_middle_east_north_africa)
    "south_asia" -> stringResource(R.string.cuisine_region_south_asia)
    "east_asia" -> stringResource(R.string.cuisine_region_east_asia)
    "southeast_asia" -> stringResource(R.string.cuisine_region_southeast_asia)
    "europe" -> stringResource(R.string.cuisine_region_europe)
    "americas" -> stringResource(R.string.cuisine_region_americas)
    "africa" -> stringResource(R.string.cuisine_region_africa)
    else -> regionKey
}
