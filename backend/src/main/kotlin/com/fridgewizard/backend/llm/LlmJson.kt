package com.fridgewizard.backend.llm

import kotlinx.serialization.json.Json

/**
 * LLM sağlayıcısıyla konuşan HTTP istemcisinin paylaşılan JSON yapılandırması
 * (issue #3, #11).
 *
 * - `ignoreUnknownKeys = true`: sağlayıcı yanıt şemasına yeni alan eklediğinde
 *   istemci kırılmaz.
 * - `explicitNulls = false`: `null` alanlar tel üzerine yazılmaz; aksi halde
 *   multimodal istekte her metin parçası `"inlineData": null` veya tanımsız
 *   düşünme bütçesi `"thinkingConfig": null` taşır.
 *
 * Üretim istemcisi (`Application.kt`) ve tel biçimini sınayan birim testleri
 * aynı örneği kullanır; böylece serileştirme ayarındaki bir sapma testte
 * doğrudan yakalanır.
 */
val LlmJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}
