package br.com.psicoagenda.security

/**
 * Bloqueio ao retornar do segundo plano usando tempo monotônico (SystemClock.elapsedRealtime).
 * Alterar hora/data do Android não pode estender uma sessão desbloqueada.
 */
object LockPolicy {
    const val TIMEOUT_MS: Long = 5L * 60_000L

    /**
     * backgroundAtElapsed=-1 indica que não saiu do primeiro plano.
     * Se o contador voltar para trás (ex.: reinício), bloqueamos por precaução.
     */
    fun shouldLock(backgroundAtElapsed: Long, nowElapsed: Long): Boolean {
        if (backgroundAtElapsed < 0L) return false
        if (nowElapsed < backgroundAtElapsed) return true
        return nowElapsed - backgroundAtElapsed >= TIMEOUT_MS
    }
}
