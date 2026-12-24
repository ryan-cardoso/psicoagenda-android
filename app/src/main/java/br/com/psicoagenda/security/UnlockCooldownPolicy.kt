package br.com.psicoagenda.security

/**
 * Política pura de cooldown progressivo para tentativas falhas de desbloqueio.
 *
 * Nunca apaga dados: apenas impõe espera crescente antes de nova tentativa
 * e zera o contador após um desbloqueio bem-sucedido.
 */
object UnlockCooldownPolicy {
    const val FIRST_THRESHOLD = 5
    const val FIRST_COOLDOWN_MS = 30_000L
    const val SECOND_THRESHOLD = 10
    const val SECOND_COOLDOWN_MS = 120_000L

    data class State(
        val failedAttempts: Int = 0,
        val cooldownUntilMs: Long = 0L
    )

    fun cooldownDurationFor(failedAttempts: Int): Long = when {
        failedAttempts >= SECOND_THRESHOLD -> SECOND_COOLDOWN_MS
        failedAttempts >= FIRST_THRESHOLD -> FIRST_COOLDOWN_MS
        else -> 0L
    }

    fun remainingCooldownMs(state: State, nowMs: Long): Long {
        val maxDuration = cooldownDurationFor(state.failedAttempts)
        if (maxDuration == 0L || state.cooldownUntilMs <= nowMs) return 0L
        // Evita bloqueio exagerado caso o relógio do aparelho tenha voltado para trás.
        return minOf(state.cooldownUntilMs - nowMs, maxDuration)
    }

    fun canAttempt(state: State, nowMs: Long): Boolean =
        remainingCooldownMs(state, nowMs) == 0L

    fun recordFailure(previous: State, nowMs: Long): State {
        val attempts = previous.failedAttempts.coerceAtLeast(0).let {
            if (it == Int.MAX_VALUE) Int.MAX_VALUE else it + 1
        }
        val duration = cooldownDurationFor(attempts)
        val until = when {
            duration == 0L -> 0L
            nowMs > Long.MAX_VALUE - duration -> Long.MAX_VALUE
            else -> nowMs + duration
        }
        return State(failedAttempts = attempts, cooldownUntilMs = until)
    }

    fun reset(): State = State(failedAttempts = 0, cooldownUntilMs = 0L)

    fun formatRemainingSeconds(remainingMs: Long): Long =
        if (remainingMs <= 0L) 0L else (remainingMs + 999L) / 1000L
}

class UnlockCooldownException(
    val remainingMs: Long,
    message: String
) : IllegalStateException(message)
