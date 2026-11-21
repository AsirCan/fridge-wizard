package com.fridgewizard.app.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionSpring
import com.fridgewizard.app.ui.theme.motionTween

/**
 * `LazyColumn` kalemlerinin ekleme/silme/yer değiştirme animasyonu (issue #25).
 *
 * Yerleşim kayması `tween` değil `spring` ile sürülür: kalem ne kadar yol
 * alacaksa süre de o kadar uzar; sabit süre uzun listelerde ya çok yavaş ya
 * çok sert görünürdü.
 *
 * Azaltılmış hareket tercihinde boş `Modifier` döner — animasyon kurulmaz,
 * kalem doğrudan yerini alır.
 */
@Composable
fun LazyItemScope.listItemMotion(): Modifier {
    if (LocalReduceMotion.current) return Modifier
    return Modifier.animateItem(
        fadeInSpec = listFadeInSpec(),
        placementSpec = listPlacementSpec(),
        fadeOutSpec = listFadeOutSpec(),
    )
}

/**
 * `LazyVerticalGrid` kalemlerinin ekleme/silme/yer değiştirme animasyonu
 * (issue #241, Faz 5). [LazyItemScope.listItemMotion] ile aynı hareket
 * token'larını paylaşır.
 */
@Composable
fun LazyGridItemScope.listItemMotion(): Modifier {
    if (LocalReduceMotion.current) return Modifier
    return Modifier.animateItem(
        fadeInSpec = listFadeInSpec(),
        placementSpec = listPlacementSpec(),
        fadeOutSpec = listFadeOutSpec(),
    )
}

@Composable
private fun listFadeInSpec() = motionTween<Float>(MotionTokens.DURATION_MEDIUM_MILLIS)

@Composable
private fun listPlacementSpec() = motionSpring<IntOffset>(visibilityThreshold = IntOffset.VisibilityThreshold)

@Composable
private fun listFadeOutSpec() = motionTween<Float>(MotionTokens.DURATION_SHORT_MILLIS)

/**
 * Kaydırılabilir bir `Column` içindeki listelerde ekleme/silme animasyonu.
 *
 * Neden ayrı bir bileşen: malzeme listesi ve tanıma adayları `LazyColumn`
 * değil — ikisi de `verticalScroll`'lu bir `Column`'un ortasında duruyor,
 * `LazyColumn` oraya konamaz (sonsuz yükseklik kısıtı). `animateItem` de
 * yalnız lazy listelerde çalışır.
 *
 * Asıl zorluk şu: silinen kalem veriden **anında** düşer, oysa çıkış
 * animasyonunun oynayacak zamana ihtiyacı var. Bu yüzden kalem, animasyonu
 * bitene kadar bileşim ağacında tutulur ve son sırasında bekletilir
 * (bkz. [AnimatedListOrdering]).
 *
 * [keyOf] listede benzersiz bir kimlik döndürmelidir.
 */
@Composable
fun <T : Any> AnimatedItemColumn(
    items: List<T>,
    keyOf: (T) -> Any,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(8.dp),
    itemContent: @Composable (T) -> Unit,
) {
    if (LocalReduceMotion.current) {
        if (items.isEmpty()) return
        Column(modifier = modifier, verticalArrangement = verticalArrangement) {
            items.forEach { item -> key(keyOf(item)) { itemContent(item) } }
        }
        return
    }

    val enter = fadeIn(animationSpec = motionTween(MotionTokens.DURATION_MEDIUM_MILLIS)) +
        expandVertically(
            animationSpec = motionTween(MotionTokens.DURATION_MEDIUM_MILLIS),
            expandFrom = Alignment.Top,
        )
    val exit = fadeOut(animationSpec = motionTween(MotionTokens.DURATION_SHORT_MILLIS)) +
        shrinkVertically(
            animationSpec = motionTween(MotionTokens.DURATION_SHORT_MILLIS),
            shrinkTowards = Alignment.Top,
        )

    val entries = remember { mutableStateListOf<AnimatedListEntry<T>>() }
    // Eşitleme bileşim sırasında yapılır (Compose'un kendi `AnimatedContent`'i
    // de böyle yapar): yeni kalem eklendiği karede çizilmeli, bir kare
    // gecikmemeli. Yazım okumadan önce geldiği ve sonuç sabitlendiği için
    // döngüye girmez.
    entries.syncWith(items, keyOf)

    // Hiç kalem yokken düğüm bile üretilmez: aksi halde sıfır yükseklikli bir
    // `Column`, üstteki kabın `spacedBy` boşluğunu yine de tüketirdi.
    if (entries.isEmpty()) return

    Column(modifier = modifier, verticalArrangement = verticalArrangement) {
        entries.forEach { entry ->
            key(entry.key) {
                AnimatedVisibility(visibleState = entry.visibility, enter = enter, exit = exit) {
                    itemContent(entry.value)
                }
            }
        }
    }
}

/** Ekrandaki bir kalem ve görünürlük durumu. */
private class AnimatedListEntry<T>(
    val key: Any,
    initialValue: T,
    val visibility: MutableTransitionState<Boolean>,
) {
    var value: T by mutableStateOf(initialValue)
}

/**
 * Gelen veriyi ekrandaki kalemlerle eşitler: yeni kalemler girişe, listeden
 * düşenler çıkışa alınır, çıkışı biten kalem ağaçtan silinir.
 */
private fun <T : Any> SnapshotStateList<AnimatedListEntry<T>>.syncWith(
    items: List<T>,
    keyOf: (T) -> Any,
) {
    val incoming = LinkedHashMap<Any, T>(items.size.coerceAtLeast(1))
    items.forEach { incoming[keyOf(it)] = it }

    val existing = associateBy { it.key }
    val merged = AnimatedListOrdering.merge(map { it.key }, incoming.keys.toList())

    val next = ArrayList<AnimatedListEntry<T>>(merged.size)
    merged.forEach { entryKey ->
        val entry = existing[entryKey]
        val value = incoming[entryKey]
        when {
            // Yeni kalem: görünmez doğar, hemen girişe geçer.
            entry == null -> if (value != null) {
                next += AnimatedListEntry(
                    key = entryKey,
                    initialValue = value,
                    visibility = MutableTransitionState(false).apply { targetState = true },
                )
            }
            // Duran ya da geri gelen kalem (silinirken yeniden eklenmiş olabilir).
            value != null -> {
                entry.value = value
                entry.visibility.targetState = true
                next += entry
            }
            // Çıkışı bitti: artık ağaçta tutmanın anlamı yok.
            entry.visibility.isIdle && !entry.visibility.currentState -> Unit
            // Çıkışa alınır ve animasyon bitene dek yerinde bekler.
            else -> {
                entry.visibility.targetState = false
                next += entry
            }
        }
    }

    // Kimlik karşılaştırması: içerik aynıysa listeye hiç dokunulmaz, aksi halde
    // her bileşimde gereksiz bir geçersizleştirme doğardı.
    if (next.size != size || next.indices.any { next[it] !== this[it] }) {
        clear()
        addAll(next)
    }
}

/**
 * Ekrandaki sıra ile gelen veri sırasını birleştirir.
 *
 * Listeden düşen kalem, çıkış animasyonu bitene kadar **eski komşusunun
 * ardında** kalır. Sona atılsaydı, ortadan silinen bir kalem önce listenin
 * dibine zıplar, sonra kaybolurdu.
 *
 * Saf tutuldu: sıra mantığı cihaz ve Compose olmadan test edilir.
 */
object AnimatedListOrdering {
    /**
     * @param previousOrder ekranda hâlihazırda duran kalemlerin sırası
     * @param incomingOrder verinin yeni sırası
     * @return çizilecek sıra: [incomingOrder] artı yalnız [previousOrder]'da
     *   kalanlar, eski yerlerinde
     */
    fun <K> merge(previousOrder: List<K>, incomingOrder: List<K>): List<K> {
        if (previousOrder.isEmpty()) return incomingOrder
        val incomingKeys = incomingOrder.toHashSet()
        if (previousOrder.all { it in incomingKeys }) return incomingOrder

        val result = incomingOrder.toMutableList()
        previousOrder.forEachIndexed { index, key ->
            if (key in incomingKeys) return@forEachIndexed
            // Kendinden önce gelen ve hâlâ çizilen en yakın komşusunun ardına
            // konur. Arka arkaya silinen kalemler de böyle sıralarını korur:
            // önceki silinenler bu noktada listeye çoktan girmiş olur.
            val anchor = (index - 1 downTo 0).asSequence()
                .map { result.indexOf(previousOrder[it]) }
                .firstOrNull { it >= 0 }
            result.add(if (anchor == null) 0 else anchor + 1, key)
        }
        return result
    }
}
