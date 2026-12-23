package br.com.psicoagenda.ui

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Seleção da paleta, fallback de preferências antigas salvas e contraste
 * WCAG AA da nova opção "Verde-Petróleo" (#0F5C5C), sem tocar o padrão Índigo.
 */
class ThemePaletteTest {

    @Test
    fun defaultPaletteIsCurrentIndigo() {
        // A primeira instalação e as preferências antigas permanecem no padrão atual.
        assertEquals(ThemePaletteId.INDIGO, ThemePaletteId.entries.first())
        assertEquals(0xFF5967A8L, ThemePaletteId.INDIGO.previewArgb)
        assertTrue(ThemePaletteId.INDIGO.displayName.contains("padrão"))
    }

    @Test
    fun petrolPaletteUsesSignatureColor() {
        assertEquals(0xFF0F5C5CL, PetroleoPalette.PRIMARY_SIGNATURE)
        assertEquals(0xFF0F5C5CL, PetroleoPalette.LIGHT.primary)
        assertEquals(0xFF0F5C5CL, ThemePaletteId.PETROLEO.previewArgb)
        assertEquals(PetroleoPalette.DARK, PetroleoPalette.schemeFor(dark = true))
        assertEquals(PetroleoPalette.LIGHT, PetroleoPalette.schemeFor(dark = false))
    }

    @Test
    fun storedValueResolutionFallsBackToDefault() {
        // Instalação antiga sem a chave "palette" gravada.
        assertEquals(ThemePaletteId.INDIGO, ThemePaletteId.fromStored(null))
        assertEquals(ThemePaletteId.INDIGO, ThemePaletteId.fromStored(""))
        // Valores desconhecidos ou em caixa errada nunca quebram a preferência.
        assertEquals(ThemePaletteId.INDIGO, ThemePaletteId.fromStored("azul"))
        assertEquals(ThemePaletteId.INDIGO, ThemePaletteId.fromStored("PETROLEO"))
        assertEquals(ThemePaletteId.INDIGO, ThemePaletteId.fromStored("petroleo "))
        assertEquals(ThemePaletteId.INDIGO, ThemePaletteId.fromStored("indigo"))
        assertEquals(ThemePaletteId.PETROLEO, ThemePaletteId.fromStored("petroleo"))
    }

    @Test
    fun petrolOptionIsClearlyNamed() {
        val names = ThemePaletteId.entries.joinToString(" | ") { it.displayName }
        assertTrue(names.contains("Petróleo"))
        assertTrue(names.contains("Índigo"))
        assertEquals("petroleo", ThemePaletteId.PETROLEO.storedId)
        assertEquals("indigo", ThemePaletteId.INDIGO.storedId)
    }

    @Test
    fun petrolLightContrastMeetsWcagAA() = assertContrast(PetroleoPalette.LIGHT)

    @Test
    fun petrolDarkContrastMeetsWcagAA() = assertContrast(PetroleoPalette.DARK)

    private fun assertContrast(scheme: PetroleoScheme) {
        val pairs = listOf(
            scheme.onSurface to scheme.surface,
            scheme.onBackground to scheme.background,
            scheme.onSurfaceVariant to scheme.surfaceVariant,
            scheme.onPrimary to scheme.primary,
            scheme.onPrimaryContainer to scheme.primaryContainer,
            scheme.secondary to scheme.background,
            scheme.error to scheme.surface,
            scheme.onError to scheme.error
        )
        for ((text, background) in pairs) {
            val ratio = contrast(text, background)
            assertTrue(
                "Contraste ${"%.2f".format(ratio)} abaixo de AA (4,5) para $text sobre $background",
                ratio >= 4.5
            )
        }
    }

    /** Luminância relativa e contraste conforme WCAG 2.1. */
    private fun luminance(argb: Long): Double {
        fun channel(value: Int): Double {
            val c = value / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = channel(((argb shr 16) and 0xFFL).toInt())
        val g = channel(((argb shr 8) and 0xFFL).toInt())
        val b = channel((argb and 0xFFL).toInt())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(foreground: Long, background: Long): Double {
        val a = luminance(foreground)
        val b = luminance(background)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }
}