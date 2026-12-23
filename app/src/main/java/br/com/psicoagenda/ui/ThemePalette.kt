package br.com.psicoagenda.ui

/**
 * Paletas de cores selecionáveis do aplicativo. Modelo PURO (sem Android) para
 * permitir testar em JVM a seleção, o fallback de preferências antigas e o
 * contraste WCAG AA.
 *
 * A paleta padrão de instalação é [INDIGO] (#5967A8): apps atualizados de
 * versões anteriores, ou sem a chave de preferência gravada, mantêm exatamente
 * o visual já existente.
 */
enum class ThemePaletteId(val storedId: String, val displayName: String) {
    /** Paleta padrão atual (#5967A8), com seleção livre da cor principal. */
    INDIGO("indigo", "Índigo (padrão)"),

    /** Nova opção minimalista: verde-petróleo #0F5C5C com neutros sálvia/areia. */
    PETROLEO("petroleo", "Verde-Petróleo");

    companion object {
        /**
         * Resolve um valor lido das preferências. Chave ausente (instalação
         * antiga), valor vazio ou desconhecido caem em [INDIGO], sem quebrar
         * preferências já salvas.
         */
        fun fromStored(value: String?): ThemePaletteId =
            entries.firstOrNull { it.storedId == value } ?: INDIGO
    }

    /** Cor principal usada na pré-visualização da paleta nas configurações. */
    val previewArgb: Long get() = when (this) {
        INDIGO -> 0xFF5967A8L
        PETROLEO -> PetroleoPalette.PRIMARY_SIGNATURE
    }

    /** Cor neutra usada na pré-visualização da paleta nas configurações. */
    val previewNeutralArgb: Long get() = when (this) {
        INDIGO -> 0xFF647099L
        PETROLEO -> PetroleoPalette.LIGHT.secondary
    }
}

/**
 * Paleta "Petróleo Minimalista": assinatura #0F5C5C, neutros suaves
 * sálvia/areia e cores semânticas contidas. Todos os pares texto/fundo abaixo
 * atendem ao contraste WCAG AA (≥ 4,5:1), verificado em teste JVM.
 *
 * No tema escuro a cor principal é clareada para #6FBFB0 (mesma família de
 * matiz petróleo) porque #0F5C5C sobre superfícies escuras não alcança o
 * contraste AA exigido para texto.
 */
object PetroleoPalette {
    /** Cor de assinatura da paleta, idêntica nas duas versões. */
    const val PRIMARY_SIGNATURE = 0xFF0F5C5CL

    val LIGHT = PetroleoScheme(
        primary = 0xFF0F5C5CL,
        onPrimary = 0xFFFFFFFFL,
        primaryContainer = 0xFFCFE3DEL,
        onPrimaryContainer = 0xFF123B36L,
        secondary = 0xFF4E6D65L,
        background = 0xFFF4F5F0L,
        onBackground = 0xFF26302CL,
        surface = 0xFFFFFFFFL,
        onSurface = 0xFF26302CL,
        surfaceVariant = 0xFFE6EBE6L,
        onSurfaceVariant = 0xFF5A6660L,
        error = 0xFFB0576AL,
        onError = 0xFFFFFFFFL
    )

    val DARK = PetroleoScheme(
        primary = 0xFF6FBFB0L,
        onPrimary = 0xFF08221EL,
        primaryContainer = 0xFF1E4A43L,
        onPrimaryContainer = 0xFFBCE8DEL,
        secondary = 0xFFA8CCC3L,
        background = 0xFF101614L,
        onBackground = 0xFFE1E7E3L,
        surface = 0xFF171E1BL,
        onSurface = 0xFFE1E7E3L,
        surfaceVariant = 0xFF24302BL,
        onSurfaceVariant = 0xFFB9C7C0L,
        error = 0xFFD69A9AL,
        onError = 0xFF2A1414L
    )

    fun schemeFor(dark: Boolean): PetroleoScheme = if (dark) DARK else LIGHT
}

/** Slots semânticos consumidos pelo tema Material 3 na paleta Petróleo. */
data class PetroleoScheme(
    val primary: Long,
    val onPrimary: Long,
    val primaryContainer: Long,
    val onPrimaryContainer: Long,
    val secondary: Long,
    val background: Long,
    val onBackground: Long,
    val surface: Long,
    val onSurface: Long,
    val surfaceVariant: Long,
    val onSurfaceVariant: Long,
    val error: Long,
    val onError: Long
)