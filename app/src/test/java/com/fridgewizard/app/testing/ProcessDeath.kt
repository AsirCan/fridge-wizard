package com.fridgewizard.app.testing

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.fail

/**
 * Süreç ölümünü taklit eder (issue #16, ADR-0014).
 *
 * Sistem uygulamayı arka planda öldürdüğünde olan şey budur: `SavedStateHandle`
 * içeriği bir Bundle'a yazılır, süreç ölür, kullanıcı geri döndüğünde uygulama
 * **sıfırdan** kurulur ve ViewModel yeni bir handle'la, yalnız o Bundle'daki
 * verilerle doğar. Bu yardımcı da handle'ın içeriğini kopyalayıp yeni bir handle
 * kurar; ViewModel'in eski örneği testte bilinçli olarak terk edilir.
 *
 * Kopyalarken her değerin Bundle'a sığan bir ilkel olduğu **doğrulanır**. Bu
 * kontrol olmadan yardımcı kendi kendini kandırırdı: handle'a doğrudan bir
 * `List<Ingredient>` konsaydı buradan memnuniyetle geçerdi, gerçek süreç ölümü
 * ise onu taşımazdı — test yeşil, uygulama veri kaybediyor olurdu.
 */
fun SavedStateHandle.afterProcessDeath(): SavedStateHandle {
    val bundled = keys().associateWith { key ->
        val value = get<Any?>(key)
        assertBundleSafe(key, value)
        value
    }
    return SavedStateHandle(bundled)
}

/**
 * Bilinçli olarak dar bir liste: bu depoda handle'a yalnız bu tipler yazılır
 * (ADR-0014 Karar 3), karmaşık durum kendi vekiline serileştirilip `String`
 * olarak saklanır. Liste genişletilecekse önce o karar gözden geçirilmeli.
 */
private fun assertBundleSafe(key: String, value: Any?) {
    val isSafe = when (value) {
        null, is String, is Int, is Long, is Boolean, is Double, is Float -> true
        else -> false
    }
    if (!isSafe) {
        fail(
            "SavedStateHandle['$key'] Bundle'a sığmayan bir değer taşıyor: " +
                "${value!!::class.simpleName}. Süreç ölümünde bu değer kaybolur. " +
                "Karmaşık durum SavedStateCodec ile serileştirilmeli (ADR-0014).",
        )
    }
}
