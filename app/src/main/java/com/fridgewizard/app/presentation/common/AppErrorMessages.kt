package com.fridgewizard.app.presentation.common

import androidx.annotation.StringRes
import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.presentation.ingredients.IngredientInputError

/** Domain hatasını kullanıcıya gösterilecek yerelleştirilmiş metne eşler (ROADMAP 8.2.1). */
@StringRes
fun AppError.toMessageRes(): Int = when (this) {
    is AppError.Validation -> R.string.error_validation
    AppError.Network -> R.string.error_network
    AppError.Timeout -> R.string.error_timeout
    is AppError.RateLimited -> R.string.error_rate_limited
    AppError.Unauthorized -> R.string.error_unauthorized
    AppError.InvalidResponse -> R.string.error_invalid_response
    AppError.ImageUnreadable -> R.string.error_image_unreadable
    is AppError.Unknown -> R.string.error_unknown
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
