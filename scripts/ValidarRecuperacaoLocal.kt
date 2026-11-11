import br.com.psicoagenda.backup.LocalBackupSelector
import java.io.File
import kotlin.io.path.createTempDirectory

fun main() {
    val dir = createTempDirectory("psa_recovery_test_").toFile()
    var passed = 0
    try {
        val old = File(dir, "auto_100.psa_local").apply { writeText("VERIFICADO-ANTIGO") }
        val new = File(dir, "auto_300.psa_local").apply { writeText("CORROMPIDO") }
        val mid = File(dir, "auto_200.psa_local").apply { writeText("VERIFICADO-MEIO") }
        val decode: (File) -> String = { f ->
            val content = f.readText()
            require(content.startsWith("VERIFICADO")) { "Corrompido" }
            content
        }
        fun checkCase(value: Boolean, title: String) {
            check(value) { title }
            passed++
            println("OK $passed: $title")
        }
        val (chosen, content) = LocalBackupSelector.latestValid(listOf(old, new, mid), decode)
        checkCase(chosen.name == mid.name, "Copia recente corrompida: usa copia anterior valida")
        checkCase(content == mid.readText(), "Conteudo retornado pertence a copia validada")
        checkCase(new.readText() == "CORROMPIDO", "Validacao nao modifica arquivo corrompido")
        val (fallback, _) = LocalBackupSelector.latestValid(listOf(new, old), decode)
        checkCase(fallback == old, "Varias tentativas independentes selecionam copia verificavel")
        val (_, current) = LocalBackupSelector.latestValid(listOf(new, mid), { f ->
            if (f.name == new.name) "VALIDO" else "OUTRO"
        })
        checkCase(current == "VALIDO", "Copia mais recente valida tem prioridade")
        checkCase(runCatching { LocalBackupSelector.latestValid(emptyList<File>(), decode) }.isFailure,
            "Sem arquivos: erro sem resultado ficticio")
        checkCase(runCatching { LocalBackupSelector.latestValid(listOf(new), decode) }.isFailure,
            "Tudo corrompido: erro sem restauracao")
        checkCase(new.isFile && old.isFile && mid.isFile, "Seletor nao apaga copias")
    } finally { dir.deleteRecursively() }
    println("PASSARAM $passed verificacoes de selecao de copias locais (Kotlin/JVM)")
}
