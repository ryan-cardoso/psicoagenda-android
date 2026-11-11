package br.com.psicoagenda.backup

fun main() {
    var total = 0
    fun checkCase(name: String, result: Boolean) { check(result) { name }; total++ }
    val clean = "dado-ficticio-de-teste-".repeat(1800).toByteArray()
    val zipped = BoundedGzip.compress(clean, 100_000, 100_000)
    checkCase("ida e volta", BoundedGzip.decompress(zipped, 100_000, 100_000).contentEquals(clean))
    checkCase("arquivo vazio rejeitado", runCatching { BoundedGzip.decompress(byteArrayOf(),100,100) }.isFailure)
    checkCase("arquivo corrompido rejeitado", runCatching { BoundedGzip.decompress(byteArrayOf(1,2,3),100,100) }.isFailure)
    checkCase("entrada excessiva rejeitada", runCatching { BoundedGzip.compress(clean,10,100_000) }.isFailure)
    checkCase("limite comprimido rejeitado", runCatching { BoundedGzip.compress(clean,100_000,10) }.isFailure)
    checkCase("bomba gzip rejeitada", runCatching { BoundedGzip.decompress(zipped, 100_000,100) }.isFailure)
    checkCase("arquivo truncado rejeitado", runCatching { BoundedGzip.decompress(zipped.copyOfRange(0,zipped.size-4),100_000,100_000) }.isFailure)
    checkCase("limite exato de saída válido", BoundedGzip.decompress(zipped,100_000,clean.size).size == clean.size)
    checkCase("limite insuficiente rejeitado", runCatching { BoundedGzip.decompress(zipped,100_000,clean.size-1) }.isFailure)
    checkCase("limite de origem comprimida", runCatching { BoundedGzip.decompress(zipped,zipped.size-1,clean.size) }.isFailure)
    println("OK: $total verificações de arquivos compactados")
}
