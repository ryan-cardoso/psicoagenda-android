package br.com.psicoagenda.backup

import java.io.File

internal object AutoBackupCadence {
    private const val MIN_INTERVAL_MILLIS = 24 * 60 * 60 * 1000L

    /** Ajuste para trás no relógio não transforma uma cópia em "recente" por dias. */
    fun canSkip(nowMillis: Long, lastBackupMillis: Long, hasLocalCopies: Boolean): Boolean =
        hasLocalCopies && lastBackupMillis in 1..nowMillis &&
            nowMillis - lastBackupMillis < MIN_INTERVAL_MILLIS

    /**
     * O número do nome serve para ordenar cópias, não para mostrar ao usuário.
     * Preserve a ordem de criação mesmo quando uma cópia antiga ficou com data futura.
     */
    fun nextFilenameTimestamp(nowMillis: Long, previousFiles: List<File>): Long {
        val previous = previousFiles.mapNotNull(LocalBackupSelector::filenameTimestamp).maxOrNull()
        if (previous == null || previous < nowMillis) return nowMillis.coerceAtLeast(0L)
        check(previous < Long.MAX_VALUE) { "Não foi possível ordenar uma nova cópia local." }
        return previous + 1
    }
    /** Uma cópia recente só cobre o aparelho se a última cópia puder ser lida e validada. */
    fun canSkip(nowMillis: Long, lastBackupMillis: Long, files: List<File>,
                verify: (File) -> Unit): Boolean {
        if (!canSkip(nowMillis, lastBackupMillis, files.isNotEmpty())) return false
        val newest = LocalBackupSelector.newestFirst(files).first()
        return try {
            verify(newest)
            true
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}
