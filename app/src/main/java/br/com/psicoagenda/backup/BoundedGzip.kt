package br.com.psicoagenda.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Compactação com limite explícito na entrada E na saída; rejeita gzip bombs. */
object BoundedGzip {
    fun compress(bytes: ByteArray, maxRaw: Int, maxCompressed: Int): ByteArray {
        require(bytes.size in 1..maxRaw) { "Tamanho descompactado inválido." }
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(bytes) }
        val encoded = out.toByteArray()
        require(encoded.size in 1..maxCompressed) { "Arquivo compactado excede o limite." }
        return encoded
    }

    fun decompress(bytes: ByteArray, maxCompressed: Int, maxRaw: Int): ByteArray {
        require(bytes.size in 1..maxCompressed) { "Tamanho comprimido inválido." }
        val output = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(bytes)).use { stream ->
            val buffer = ByteArray(8192)
            while (true) {
                val n = stream.read(buffer)
                if (n == -1) break
                require(n <= maxRaw - output.size()) { "Arquivo descompactado excede o limite." }
                output.write(buffer, 0, n)
            }
            buffer.fill(0)
        }
        return output.toByteArray().also { require(it.isNotEmpty()) { "Conteúdo de backup vazio." } }
    }
}
