package com.fridgewizard.app.presentation.common

import androidx.annotation.StringRes
import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.app.presentation.account.AccountSignInError
import com.fridgewizard.app.presentation.ingredients.IngredientInputError

/** Domain hatasını kullanıcıya gösterilecek yerelleştirilmiş metne eşler (ROADMAP 8.2.1). */
@StringRes
fun AppError.toMessageRes(): Int = when (this) {
    // Injection guardrail'i (issue #10): kullanıcıya nedeni anlaşılır, model/sunucu
    // metni içermeyen yerelleştirilmiş mesaj gösterilir.
    is AppError.Validation -> when (code) {
        // Geçersiz içe aktarma bağlantısı malzeme değil, geçersiz link mesajını almalı.
        ValidationCode.INVALID_IMPORT_URL -> R.string.error_invalid_import_url
        ValidationCode.SUSPICIOUS_INGREDIENT_NAME -> R.string.error_suspicious_ingredient
        else -> R.string.error_validation
    }
    AppError.Network -> R.string.error_network
    // Ham SSL istisnası hiçbir zaman UI'a taşınmaz (issue #37): kullanıcı
    // yalnız yerelleştirilmiş, eyleme dönük metni görür.
    AppError.InsecureConnection -> R.string.error_insecure_connection
    AppError.Timeout -> R.string.error_timeout
    is AppError.RateLimited -> R.string.error_rate_limited
    AppError.ServiceCapacityExhausted -> R.string.error_service_capacity_exhausted
    AppError.Unauthorized -> R.string.error_unauthorized
    AppError.InvalidResponse -> R.string.error_invalid_response
    AppError.PayloadTooLarge -> R.string.error_payload_too_large
    AppError.ContentBlocked -> R.string.error_content_blocked
    AppError.ImageUnreadable -> R.string.error_image_unreadable
    // Tanıma sonucu boş geldiğinde nedeni ayrı ayrı söylenir (issue #3):
    // "yiyecek yok" ile "fotoğraf net değil" farklı eylem gerektirir.
    AppError.NoFoodInImage -> R.string.error_no_food_in_image
    AppError.RecognitionUnclear -> R.string.error_recognition_unclear
    AppError.CameraUnavailable -> R.string.error_camera_unavailable
    // Bağlantı açıldı, sayfa okundu, tarif verisi yok (issue #150). Metin
    // kullanıcıyı suçlamıyor: yapabileceği tek şey başka bir site denemek.
    AppError.NoRecipeAtLink -> R.string.error_no_recipe_at_link
    AppError.ImportRefusedBySite -> R.string.error_import_refused_by_site
    AppError.ImportPageNotFound -> R.string.error_import_page_not_found
    AppError.ImportSiteError -> R.string.error_import_site_error
    // Zorunlu güncelleme kapısı ve kill switch (issue #237).
    AppError.UpdateRequired -> R.string.error_update_required
    AppError.FeatureTemporarilyUnavailable -> R.string.error_feature_temporarily_unavailable
    is AppError.Unknown -> R.string.error_unknown
}

/**
 * AI içerik bildirimi akışına özel hata metni eşlemesi (issue #235):
 * saatlik bildirim hız sınırında (429) ve bildirim doğrulama kodlarında
 * bildirim bağlamına özgü mesaj gösterir, diğer hatalarda ortak
 * [toMessageRes] eşlemesini kullanır.
 */
@StringRes
fun AppError.toReportMessageRes(): Int = when (this) {
    is AppError.RateLimited -> R.string.report_error_rate_limited
    is AppError.Validation -> when (code) {
        ValidationCode.INVALID_REPORT_REASON,
        ValidationCode.INVALID_REPORT_PAYLOAD,
        -> R.string.error_invalid_report
        else -> toMessageRes()
    }
    else -> toMessageRes()
}

/** Form girdi hatasını yerelleştirilmiş metne eşler. */
@StringRes
fun IngredientInputError.toMessageRes(): Int = when (this) {
    IngredientInputError.NAME_REQUIRED -> R.string.input_error_name_required
    IngredientInputError.NAME_TOO_LONG -> R.string.input_error_name_too_long
    IngredientInputError.QUANTITY_INVALID -> R.string.input_error_quantity_invalid
    IngredientInputError.UNIT_UNKNOWN -> R.string.input_error_unit_unknown
    IngredientInputError.DUPLICATE_INGREDIENT -> R.string.input_error_duplicate
    IngredientInputError.TOO_MANY_INGREDIENTS -> R.string.input_error_too_many
    IngredientInputError.MAX_TIME_INVALID -> R.string.input_error_max_time
    IngredientInputError.EMPTY_INGREDIENTS -> R.string.input_error_empty_ingredients
}

/**
 * Credential Manager hataları (issue #103).
 *
 * [AccountSignInError.CANCELLED] burada bilerek eşlenmiyor: kullanıcı kendi
 * vazgeçtiğinde hata gösterilmez ve ViewModel onu duruma hiç yazmaz. Yine de
 * `when` tam olmalı — enum'a yeni bir değer eklendiğinde derleyici burayı
 * göstersin diye.
 */
@StringRes
fun AccountSignInError.toMessageRes(): Int = when (this) {
    AccountSignInError.CANCELLED -> R.string.account_error_unknown
    AccountSignInError.NO_ACCOUNT -> R.string.account_error_no_account
    AccountSignInError.PROVIDER_UNAVAILABLE -> R.string.account_error_provider_unavailable
    AccountSignInError.UNSUPPORTED -> R.string.account_error_unsupported
    AccountSignInError.TRANSIENT -> R.string.account_error_transient
    AccountSignInError.UNKNOWN -> R.string.account_error_unknown
}
