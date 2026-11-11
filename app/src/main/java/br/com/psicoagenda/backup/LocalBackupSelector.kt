package br.com.psicoagenda.backup

import java.io.File

/**
 * Examina cópias da mais recente para a mais antiga, sem modificar o banco.
 * Uma cópia só pode ser selecionada se a operação de leitura, autenticação e
 * validação completa de conteúdo tiver terminado sem exceção.
 *
 * A GRAVAÇÃO da restauração deve acontecer fora deste laço: um erro de banco
 * jamais deve ser interpretado como erro de arquivo e disparar outra restauração.
 */
object LocalBackupSelector {
    fun <T : Any> latestValid(files: List<File>, verify: (File) -> T): Pair<File, T> {
        require(files.isNotEmpty()) { "Não há cópias automáticas neste aparelho." }
        val sorted = files.sortedByDescending { it.name }
        for (file in sorted) {
            val validated = try { verify(file) } catch (_: Exception) { null }
            if (validated != null) return file to validated
        }
        throw IllegalArgumentException(
            "Nenhuma cópia automática local pôde ser validada. Os dados atuais foram preservados. " +
                "Use um backup portátil .psa externo, se disponível."
        )
    }
}
