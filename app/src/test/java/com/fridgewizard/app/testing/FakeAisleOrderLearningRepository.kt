package com.fridgewizard.app.testing

import com.fridgewizard.app.core.model.AisleOrderLearner
import com.fridgewizard.app.core.model.ShoppingTrip
import com.fridgewizard.app.domain.repository.AisleOrderLearningRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Bellek içi öğrenme deposu.
 *
 * Gerçek deponun **tur sınırı kuralını** da taklit eder: iki işaretleme arası
 * eşiği aşarsa yeni tur açılır. Kural gevşetilseydi ViewModel testleri
 * gerçekte olmayan bir davranışı doğrulardı.
 */
class FakeAisleOrderLearningRepository(
    initialTrips: List<ShoppingTrip> = emptyList(),
) : AisleOrderLearningRepository {

    private val _trips = MutableStateFlow(initialTrips)
    val trips: List<ShoppingTrip> get() = _trips.value

    var resetCount: Int = 0
        private set

    private var lastCheckAt: Long? = null

    override fun observeTrips(): Flow<List<ShoppingTrip>> = _trips

    override suspend fun recordCheck(aisleId: String, atEpochMillis: Long) {
        val previous = lastCheckAt
        val startsNewTrip = _trips.value.isEmpty() ||
            previous == null ||
            atEpochMillis - previous > AisleOrderLearningRepository.TRIP_GAP_MILLIS

        _trips.value = if (startsNewTrip) {
            _trips.value + ShoppingTrip(listOf(aisleId))
        } else {
            val open = _trips.value.last()
            _trips.value.dropLast(1) +
                AisleOrderLearner.normalizeTrip(open.aisleIdsInOrder + aisleId)
        }
        lastCheckAt = atEpochMillis
    }

    override suspend fun reset() {
        resetCount++
        _trips.value = emptyList()
        lastCheckAt = null
    }
}
