package com.fridgewizard.app.presentation.camera

/**
 * Kamera izni durum modeli (issue #4).
 * Runtime kamera izin akışının aşamalarını temsil eder.
 */
enum class CameraPermissionState {
    /** İzin henüz istenmedi. */
    NOT_REQUESTED,

    /** Kullanıcı izni reddetti; açıklama/eğitim kartı (rationale) gösterilmeli. */
    SHOW_RATIONALE,

    /** Kamera izni verildi. */
    GRANTED,

    /** Kullanıcı izni kalıcı olarak reddetti ("Bir daha sorma"); Ayarlar'a yönlendirilmeli. */
    PERMANENTLY_DENIED,
}
