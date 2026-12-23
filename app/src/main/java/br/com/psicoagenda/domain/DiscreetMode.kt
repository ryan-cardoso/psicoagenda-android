package br.com.psicoagenda.domain

/**
 * Modo Discreto — helper PURO (sem Android) para exibição de pacientes na tela.
 *
 * Quando ativado, a interface não mostra o nome real: exibe um código estável
 * derivado do id interno do paciente (ex.: "Paciente QF"). O código nunca depende
 * do nome, portanto é impossível vazar parte do nome real por este caminho.
 *
 * Garantias: este helper é usado somente na apresentação. Ele não altera os
 * registros do Room, a busca, o backup .psa nem a sincronização Nearby, que
 * continuam usando os dados reais.
 */
object DiscreetMode {
    /** Prefixo do apelido exibido, ex.: "Paciente QF". */
    const val LABEL = "Paciente"

    /** Alternativa quando não há nome utilizável ou id disponível. */
    const val FALLBACK = "Paciente"

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"

    /**
     * Hash FNV-1a de 32 bits sobre os bytes UTF-8: determinístico e estável
     * entre execuções e versões de JVM (não depende de ordem de listas nem do
     * estado do dispositivo).
     */
    fun hash(id: String): Int {
        var result = 2166136261.toInt() // base de deslocamento FNV (0x811C9DC5)
        for (byte in id.toByteArray(Charsets.UTF_8)) {
            result = result xor (byte.toInt() and 0xFF)
            result *= 16777619 // primo FNV (0x01000193)
        }
        return result
    }

    /**
     * Código estável de duas letras para o id (ex.: "QF"). O mesmo id sempre
     * produz o mesmo código, ainda que o nome mude ou a lista seja reordenada.
     * Ids em branco são rejeitados; use [label] para o comportamento seguro.
     */
    fun code(id: String): String {
        require(id.isNotBlank()) { "Identificador vazio." }
        // 32 bits do hash como Long positivo (sem sinal), com aritmética padrão.
        val bits = hash(id).toLong() and 0xFFFFFFFFL
        val first = ALPHABET[(((bits ushr 8) % 26L)).toInt()]
        val second = ALPHABET[(bits % 26L).toInt()]
        return "$first$second"
    }

    /** Apelido exibido: "Paciente " + código. Id vazio cai em [FALLBACK]. */
    fun label(id: String): String {
        if (id.isBlank()) return FALLBACK
        return "$LABEL ${code(id)}"
    }

    /**
     * Nome a exibir para um paciente. Com [enabled] falso retorna o nome real
     * (apostado; vazio ou nulo vira [FALLBACK]). Com [enabled] verdadeiro retorna
     * o apelido estável derivado do id, nunca contendo parte do nome real.
     */
    fun displayName(id: String, realName: String?, enabled: Boolean): String {
        if (!enabled) return realName?.trim().orEmpty().ifEmpty { FALLBACK }
        return label(id)
    }
}