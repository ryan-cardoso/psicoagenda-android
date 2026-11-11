import br.com.psicoagenda.backup.BackupDigest

fun expectFailure(description: String, block: () -> Unit) {
    val failed = runCatching(block).isFailure
    check(failed) { "Deveria rejeitar: $description" }
    println("OK (rejeitado): $description")
}
fun main() {
    val examples = listOf("{}", "{\"patients\":[]}", "çáão", "a".repeat(100_000))
    examples.forEachIndexed { i, source ->
        val original = source.toByteArray(Charsets.UTF_8)
        val hash = BackupDigest.of(original)
        check(hash.size == 32)
        BackupDigest.requireMatches(hash, original.clone())
        println("OK: cópia íntegra ${i + 1}")
        val altered = original.clone()
        if (altered.isEmpty()) error("Caso vazio inesperado")
        altered[altered.lastIndex] = (altered.last().toInt() xor 1).toByte()
        expectFailure("arquivo alterado ${i + 1}") { BackupDigest.requireMatches(hash, altered) }
    }
    expectFailure("digest truncado") { BackupDigest.requireMatches(ByteArray(8), "a".toByteArray()) }
    expectFailure("digest forjado") { BackupDigest.requireMatches(ByteArray(32), "a".toByteArray()) }
    println("Verificações de integridade: 10/10")
}
