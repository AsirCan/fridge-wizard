package com.fridgewizard.app.core.model

/**
 * Cihazda tutulan hesap oturumu (issue #103, ADR-0021).
 *
 * **Yalnız e-posta saklanır.** Google `sub` istemcinin hiçbir işine yaramaz —
 * eşlemeyi sunucu tutar; görünen ad ve avatar ise ikinci bir kişisel alan ve
 * Google'a ek bir ağ isteği demek olurdu. E-posta, kullanıcının hangi hesapla
 * giriş yaptığını görebilmesi için var: birden çok Google hesabı olan biri için
 * "giriş yapıldı" tek başına yetersiz bilgidir.
 *
 * Erişim belirteci ve ID token **hiçbir koşulda** buraya yazılmaz; belirteç
 * yalnız bellekte yaşar (ADR-0008).
 */
data class AccountSession(val email: String)
