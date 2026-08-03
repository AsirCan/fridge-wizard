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
    // Türkiye & Yakın
    Cuisines.TURKISH -> stringResource(R.string.cuisine_turkish)
    Cuisines.OTTOMAN -> stringResource(R.string.cuisine_ottoman)
    Cuisines.AEGEAN -> stringResource(R.string.cuisine_aegean)
    Cuisines.BLACK_SEA -> stringResource(R.string.cuisine_black_sea)
    Cuisines.SOUTHEASTERN -> stringResource(R.string.cuisine_southeastern)
    // Akdeniz & Güney Avrupa
    Cuisines.MEDITERRANEAN -> stringResource(R.string.cuisine_mediterranean)
    Cuisines.GREEK -> stringResource(R.string.cuisine_greek)
    Cuisines.ITALIAN -> stringResource(R.string.cuisine_italian)
    Cuisines.SPANISH -> stringResource(R.string.cuisine_spanish)
    Cuisines.FRENCH -> stringResource(R.string.cuisine_french)
    Cuisines.PORTUGUESE -> stringResource(R.string.cuisine_portuguese)
    // Ortadoğu & Kuzey Afrika
    Cuisines.LEBANESE -> stringResource(R.string.cuisine_lebanese)
    Cuisines.PERSIAN -> stringResource(R.string.cuisine_persian)
    Cuisines.ARAB -> stringResource(R.string.cuisine_arab)
    Cuisines.MOROCCAN -> stringResource(R.string.cuisine_moroccan)
    Cuisines.EGYPTIAN -> stringResource(R.string.cuisine_egyptian)
    Cuisines.ISRAELI -> stringResource(R.string.cuisine_israeli)
    // Güney Asya
    Cuisines.INDIAN -> stringResource(R.string.cuisine_indian)
    Cuisines.PAKISTANI -> stringResource(R.string.cuisine_pakistani)
    Cuisines.SRI_LANKAN -> stringResource(R.string.cuisine_sri_lankan)
    Cuisines.NEPALI -> stringResource(R.string.cuisine_nepali)
    // Doğu Asya
    Cuisines.CHINESE -> stringResource(R.string.cuisine_chinese)
    Cuisines.JAPANESE -> stringResource(R.string.cuisine_japanese)
    Cuisines.KOREAN -> stringResource(R.string.cuisine_korean)
    Cuisines.TAIWANESE -> stringResource(R.string.cuisine_taiwanese)
    // Güneydoğu Asya
    Cuisines.THAI -> stringResource(R.string.cuisine_thai)
    Cuisines.VIETNAMESE -> stringResource(R.string.cuisine_vietnamese)
    Cuisines.INDONESIAN -> stringResource(R.string.cuisine_indonesian)
    Cuisines.MALAYSIAN -> stringResource(R.string.cuisine_malaysian)
    Cuisines.FILIPINO -> stringResource(R.string.cuisine_filipino)
    // Avrupa
    Cuisines.GERMAN -> stringResource(R.string.cuisine_german)
    Cuisines.BRITISH -> stringResource(R.string.cuisine_british)
    Cuisines.HUNGARIAN -> stringResource(R.string.cuisine_hungarian)
    Cuisines.RUSSIAN -> stringResource(R.string.cuisine_russian)
    Cuisines.POLISH -> stringResource(R.string.cuisine_polish)
    Cuisines.SCANDINAVIAN -> stringResource(R.string.cuisine_scandinavian)
    // Amerika
    Cuisines.AMERICAN -> stringResource(R.string.cuisine_american)
    Cuisines.MEXICAN -> stringResource(R.string.cuisine_mexican)
    Cuisines.BRAZILIAN -> stringResource(R.string.cuisine_brazilian)
    Cuisines.ARGENTINIAN -> stringResource(R.string.cuisine_argentinian)
    Cuisines.PERUVIAN -> stringResource(R.string.cuisine_peruvian)
    Cuisines.CARIBBEAN -> stringResource(R.string.cuisine_caribbean)
    // Afrika
    Cuisines.ETHIOPIAN -> stringResource(R.string.cuisine_ethiopian)
    Cuisines.NIGERIAN -> stringResource(R.string.cuisine_nigerian)
    Cuisines.SOUTH_AFRICAN -> stringResource(R.string.cuisine_south_african)
    else -> cuisine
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
