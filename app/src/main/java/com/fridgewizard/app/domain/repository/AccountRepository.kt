package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.model.AccountSession
import kotlinx.coroutines.flow.Flow

/**
 * Google ile giriş oturumu (issue #103, ADR-0021).
 *
 * Giriş **isteğe bağlıdır**: bu deponun boş olması normal çalışma durumudur ve
 * hiçbir işlevi kilitlemez.
 */
interface AccountRepository {

    /** Giriş yapılmamışsa `null`. */
    val session: Flow<AccountSession?>

    /**
     * Sunucudan tekrar (replay) korumalı nonce alır.
     *
     * Nonce, ID token isteğinden **önce** gerekir: Credential Manager onu
     * Google'a verir, Google token'ın `nonce` talebine yazar.
     *
     * Hata [com.fridgewizard.app.core.common.AppResult] ile taşınır — diğer
     * uzak depolarla aynı sözleşme; `presentation` katmanı ham istisna görmez.
     */
    suspend fun issueNonce(): AppResult<String>

    /** ID token'ı sunucuyla takas eder ve oturumu kalıcı hâle getirir. */
    suspend fun signIn(idToken: String, nonce: String, email: String): AppResult<Unit>

    /**
     * Çıkış ve "tüm verilerimi sil" akışı (issue #103, #18).
     *
     * Oturum kaydını **ve** bellekteki erişim belirtecini temizler. Belirteç
     * bırakılırsa uygulama 15 dakika daha "o hesap" olarak konuşmaya devam
     * ederdi.
     *
     * Cihazdaki tarif/kiler/alışveriş verisine **dokunmaz** (ürün kararı):
     * giriş isteğe bağlı olduğu için girişsiz kullanıcı zaten aynı veriye
     * sahip; çıkışta silmek, bir kez giriş yapmış olanı cezalandırmak olurdu.
     */
    suspend fun clear()
}
