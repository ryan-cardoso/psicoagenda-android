package br.com.psicoagenda.backup

import java.security.MessageDigest

/** Usado tanto ao criar quanto ao verificar backups lidos de volta do disco. */
object BackupDigest {
    fun of(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    fun requireMatches(expected: ByteArray, actualData: ByteArray) {
        require(expected.size == 32 && MessageDigest.isEqual(expected, of(actualData))) {
            "O arquivo gravado não contém os mesmos dados do backup original."
        }
    }
}
