package br.com.psicoagenda.domain

/** Regras puras das despesas do consultório: testáveis sem Android. */
object ExpenseRules {
    /** Categorias fixas exigidas pelo controle financeiro do consultório. */
    val CATEGORIES: List<Pair<String, String>> = listOf(
        "SALA_ALUGUEL" to "Aluguel da sala",
        "CRP_CONSELHO" to "Anuidade CRP",
        "SUPERVISAO" to "Supervisão",
        "INTERNET_TELEFONE" to "Internet e telefone",
        "PLATAFORMAS" to "Plataformas",
        "OUTROS" to "Outros"
    )
    val CODES: Set<String> = CATEGORIES.map { it.first }.toSet()

    fun isKnown(code: String): Boolean = code in CODES

    fun label(code: String): String =
        CATEGORIES.firstOrNull { it.first == code }?.second ?: "Outros"

    /** Soma em centavos com detecção de estouro; listas vazias totalizam zero. */
    fun totalCents(amounts: List<Long>): Long =
        amounts.fold(0L) { total, value -> Math.addExact(total, value) }

    /** Resultado líquido do período: receitas recebidas menos despesas. Pode ser negativo. */
    fun netCents(receivedCents: Long, expensesCents: Long): Long =
        Math.subtractExact(receivedCents, expensesCents)
}