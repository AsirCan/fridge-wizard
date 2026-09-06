package com.fridgewizard.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.fridgewizard.app.core.model.AisleOrderLearner
import com.fridgewizard.app.core.model.ShoppingTrip
import com.fridgewizard.app.domain.repository.AisleOrderLearningRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Öğrenilen sıranın DataStore deposu (issue #155).
 *
 * **Room değil DataStore** ve bu bilinçli: saklanan şey en fazla
 * [AisleOrderLearner.MAX_TRIPS] turluk, tur başına birkaç kimliklik küçük bir
 * liste. Room'a taşımak bir migration ve bir tablo demekti; kazancı yoktu.
 *
 * Yan faydası önemli: veri **tercihlerle aynı DataStore dosyasında** duruyor ve
 * `UserPreferencesRepository.clear()` tüm anahtarları siliyor. Yani "tüm
 * verilerimi sil" akışı (#18, #106) bu veriyi ayrı bir adım gerektirmeden
 * kapsıyor — ayrı bir depoda olsaydı o akışa elle eklenmesi gerekir ve
 * eklenmesi unutulabilirdi (kilerde tam olarak bu olmuştu, 30 Ağustos girişi).
 *
 * Turlar `List<List<String>>` olarak JSON'a yazılıyor; çözme hiçbir koşulda
 * istisna fırlatmaz — bozuk bir kayıt öğrenmeyi sıfırlar, uygulamayı çökertmez.
 */
class DataStoreAisleOrderLearningRepository(
    private val dataStore: DataStore<Preferences>,
) : AisleOrderLearningRepository {

    private val json = Json
    private val serializer = ListSerializer(ListSerializer(String.serializer()))

    override fun observeTrips(): Flow<List<ShoppingTrip>> =
        dataStore.data.map { preferences -> preferences.readTrips() }

    override suspend fun recordCheck(aisleId: String, atEpochMillis: Long) {
        dataStore.edit { preferences ->
            val trips = preferences.readTrips().toMutableList()
            val lastCheckAt = preferences[KEY_LAST_CHECK_AT]
            val startsNewTrip = trips.isEmpty() ||
                lastCheckAt == null ||
                atEpochMillis - lastCheckAt > AisleOrderLearningRepository.TRIP_GAP_MILLIS

            if (startsNewTrip) {
                trips += ShoppingTrip(listOf(aisleId))
            } else {
                val open = trips.removeAt(trips.lastIndex)
                // Aynı reyon tur içinde tekrar işaretlenebilir; ilk görülme
                // korunur (bkz. AisleOrderLearner.normalizeTrip).
                trips += AisleOrderLearner.normalizeTrip(open.aisleIdsInOrder + aisleId)
            }

            preferences[KEY_TRIPS_JSON] = json.encodeToString(
                serializer,
                AisleOrderLearner.capped(trips).map { it.aisleIdsInOrder },
            )
            preferences[KEY_LAST_CHECK_AT] = atEpochMillis
        }
    }

    override suspend fun reset() {
        dataStore.edit { preferences ->
            preferences.remove(KEY_TRIPS_JSON)
            preferences.remove(KEY_LAST_CHECK_AT)
        }
    }

    private fun Preferences.readTrips(): List<ShoppingTrip> =
        this[KEY_TRIPS_JSON]?.let { stored ->
            runCatching { json.decodeFromString(serializer, stored).map(::ShoppingTrip) }
                .getOrNull()
        } ?: emptyList()

    companion object {
        val KEY_TRIPS_JSON = stringPreferencesKey("aisle_order_trips_json")
        val KEY_LAST_CHECK_AT = longPreferencesKey("aisle_order_last_check_at")
    }
}
