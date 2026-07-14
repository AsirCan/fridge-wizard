package com.fridgewizard.app.presentation.common

import androidx.annotation.StringRes
import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError

/** Domain hatasını kullanıcıya gösterilecek yerelleştirilmiş metne eşler (ROADMAP 8.2.1). */
@StringRes
fun AppError.toMessageRes(): Int = when (this) {
    is AppError.Validation -> R.string.error_validation
    AppError.Network -> R.string.error_network
    AppError.Timeout -> R.string.error_timeout
    is AppError.RateLimited -> R.string.error_rate_limited
    AppError.Unauthorized -> R.string.error_unauthorized
    AppError.InvalidResponse -> R.string.error_invalid_response
    is AppError.Unknown -> R.string.error_unknown
}
