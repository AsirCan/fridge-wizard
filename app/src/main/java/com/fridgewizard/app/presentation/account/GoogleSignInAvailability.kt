package com.fridgewizard.app.presentation.account

/**
 * Bu derlemede Google ile giriş kullanılabilir mi (issue #103).
 *
 * `BuildConfig` doğrudan ViewModel'den okunmuyor: `CameraAvailabilityChecker`
 * ile aynı desen — testler yeteneği açıp kapatabilsin, ViewModel derleme
 * yapılandırmasına bağlanmasın.
 */
fun interface GoogleSignInAvailability {
    operator fun invoke(): Boolean
}
