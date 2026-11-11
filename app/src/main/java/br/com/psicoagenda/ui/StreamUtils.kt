package br.com.psicoagenda.ui

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Evita APIs Java de InputStream que só existem em versões Android recentes. */
fun InputStream.readLimited(limit: Int): ByteArray {
    require(limit > 0)
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = read(buffer, 0, minOf(buffer.size, limit - output.size()))
        if (count < 0) break
        if (count == 0) {
            if (output.size() >= limit) {
                if (read() >= 0) throw IllegalArgumentException("Arquivo excede o limite permitido.")
                break
            }
            continue
        }
        output.write(buffer, 0, count)
        require(output.size() < limit) { "Arquivo excede o limite permitido." }
    }
    return output.toByteArray()
}
