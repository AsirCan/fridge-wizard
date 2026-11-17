package com.fridgewizard.app.presentation.common

import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.shared.contract.ValidationCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Bağlantıdan içe aktarma doğrulama hatasının doğru mesaja eşlendiğini doğrular. */
class AppErrorMessagesImportTest {

    @Test
    fun `gecersiz ice aktarma adresi kendi hata mesajini alir`() {
        val messageRes = AppError.Validation(ValidationCode.INVALID_IMPORT_URL).toMessageRes()

        assertEquals(R.string.error_invalid_import_url, messageRes)
        assertNotEquals(
            "geçersiz URL mesajı genel malzeme doğrulama mesajından ayrışmalı",
            R.string.error_validation,
            messageRes,
        )
    }
}
