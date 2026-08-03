package com.fridgewizard.app.presentation.camera

/**
 * Cihazın kamera donanımına sahip olup olmadığını bildiren arayüz (issue #4).
 * Test edilebilirliği kolaylaştırmak için soyutlanmıştır.
 */
fun interface CameraAvailabilityChecker {
    fun isAvailable(): Boolean
}
