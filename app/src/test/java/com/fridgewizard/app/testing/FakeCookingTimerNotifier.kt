package com.fridgewizard.app.testing

import com.fridgewizard.app.domain.repository.CookingTimerNotifier
import com.fridgewizard.app.domain.repository.CookingTimerSession

/**
 * Bildirim ve alarm çağrılarını kaydeder (issue #164).
 *
 * ViewModel'in denetlenen sorumluluğu **ne zaman** haber verdiği; bildirimin
 * gerçekten çizilip çizilmediği `AndroidCookingTimerNotifierTest`'in işi.
 */
class FakeCookingTimerNotifier : CookingTimerNotifier {

    private val _started = mutableListOf<CookingTimerSession>()
    val started: List<CookingTimerSession> get() = _started.toList()

    var cancelCount: Int = 0
        private set

    /** Çağrıların **sırası**: "önce iptal, sonra kur" gibi kurallar için. */
    private val _calls = mutableListOf<String>()
    val calls: List<String> get() = _calls.toList()

    override fun start(session: CookingTimerSession) {
        _started += session
        _calls += "start"
    }

    override fun cancel() {
        cancelCount++
        _calls += "cancel"
    }
}
