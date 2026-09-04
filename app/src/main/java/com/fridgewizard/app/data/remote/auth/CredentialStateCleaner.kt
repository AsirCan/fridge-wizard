package com.fridgewizard.app.data.remote.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException

/**
 * Çıkışta sağlayıcıdaki kimlik bilgisi durumunu temizler (issue #103).
 *
 * **Neden gerekli:** Credential Manager, son kullanılan hesabı sağlayıcı
 * tarafında hatırlar. Temizlenmezse kullanıcı çıkış yapıp tekrar girmeye
 * çalıştığında **hesap seçme ekranı gelmez**; aynı hesapla sessizce devam
 * edilir. Birden çok Google hesabı olan kullanıcı için bu, "hesap
 * değiştiremiyorum" demektir — Google'ın kendi rehberinin çıkış adımında
 * bunu istemesinin sebebi de bu.
 *
 * Ayrı arayüz: `DefaultAccountRepository` Android'e ve Credential Manager'a
 * doğrudan bağlanmasın, testleri sahte uygulamayla koşsun diye.
 */
fun interface CredentialStateCleaner {
    suspend fun clear()
}

/**
 * Gerçek uygulama.
 *
 * Uygulama context'i yeterlidir: `clearCredentialState` arayüz göstermez, o
 * yüzden `getCredential`'ın aksine Activity gerekmez.
 *
 * Hata **yutulur**: temizleme başarısız olsa bile kullanıcının çıkışı
 * gerçekleşmiş sayılmalıdır. Oturum kaydı ve erişim belirteci zaten silindi;
 * sağlayıcı tarafındaki hatırlamanın kalması, çıkışı başarısız göstermek için
 * yeterli bir sebep değil.
 */
class AndroidCredentialStateCleaner(context: Context) : CredentialStateCleaner {

    private val credentialManager = CredentialManager.create(context.applicationContext)

    override suspend fun clear() {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
            // Bilinçli olarak sessiz; yukarıdaki gerekçe.
        }
    }
}
