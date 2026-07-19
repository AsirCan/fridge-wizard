package com.fridgewizard.app.core.common

import java.text.Normalizer
import java.util.Locale

/**
 * Aksan ve Türkçe noktalı/noktasız I ayrımına duyarsız arama eşleşmesi
 * (Faz 6b F3). Kullanıcılar aksansız yazabildiği için katlama bilinçli
 * olarak kayıplıdır: `süt≈sut`, `İncir≈incir`, `Izgara≈ızgara`.
 */
object SearchText {

    fun fold(text: String): String {
        val lowered = text.lowercase(Locale.ROOT)
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        return buildString(decomposed.length) {
            decomposed.forEach { char ->
                if (char.category != CharCategory.NON_SPACING_MARK) {
                    append(if (char == 'ı') 'i' else char)
                }
            }
        }
    }

    fun matches(haystack: String, query: String): Boolean =
        fold(haystack).contains(fold(query))
}
