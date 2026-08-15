package com.fridgewizard.app.core.common

import java.util.UUID

/** Test edilebilir kimlik üretimi soyutlaması (ROADMAP 8 / 2.5). */
fun interface IdGenerator {
    fun newId(): String
}

/** Üretim varsayılanı: çakışma olasılığı ihmal edilebilir UUID v4. */
class UuidIdGenerator : IdGenerator {
    override fun newId(): String = UUID.randomUUID().toString()
}
