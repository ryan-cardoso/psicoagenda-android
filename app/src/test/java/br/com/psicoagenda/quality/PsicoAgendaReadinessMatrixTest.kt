package br.com.psicoagenda.quality

import br.com.psicoagenda.backup.AutoBackupCadence
import br.com.psicoagenda.backup.LocalBackupSelector
import br.com.psicoagenda.domain.FinancialCharge
import br.com.psicoagenda.domain.FinancialReceipt
import br.com.psicoagenda.domain.FinancialRules
import br.com.psicoagenda.domain.FinancialSummary
import br.com.psicoagenda.domain.MoneyRules
import br.com.psicoagenda.domain.SchedulingRules
import br.com.psicoagenda.domain.Slot
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Cada linha tem nome, dados e uma expectativa própria no relatório do JUnit. */
@RunWith(Parameterized::class)
class PsicoAgendaReadinessMatrixTest(private val caseName: String, private val example: () -> Unit) {
    @Test fun verifiesExpectedBehavior() = example()

    companion object {
        private const val DAY_MS = 86_400_000L
        private val refDay = LocalDate.of(2027, 12, 27)
        private val referenceTime = 1_798_000_000_000L

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun namedCases(): Collection<Array<Any>> {
            val cases = mutableListOf<Array<Any>>()
            val names = mutableSetOf<String>()
            fun example(name: String, test: () -> Unit) {
                check(names.add(name)) { "Cenário repetido: $name" }
                cases += arrayOf(name, test)
            }

            // 160: 20 valores em centavos, cada qual com entradas válidas e inválidas distintas.
            val amounts = listOf(0L, 1L, 9L, 10L, 11L, 90L, 99L, 100L, 101L, 110L,
                999L, 1_000L, 10_001L, 99_999L, 100_000L, 123_456L, 9_999_999L,
                1_000_000_010L, 1_234_567_890_099L, Long.MAX_VALUE)
            for (cents in amounts) {
                val whole = cents / 100
                val fraction = "%02d".format(Locale.ROOT, cents % 100)
                val grouped = whole.toString().reversed().chunked(3).joinToString(".").reversed()
                for ((format, input) in listOf("decimal-ponto" to "$whole.$fraction",
                    "decimal-virgula" to "$whole,$fraction", "brl-formatado" to "R\$\u00a0$grouped,$fraction",
                    "prefixo-com-zeros" to "000$whole,$fraction")) {
                    example("moeda-$format-centavos-$cents") {
                        assertEquals(input, cents, MoneyRules.parseCents(input))
                    }
                }
                for ((format, input) in listOf("fracao-extra" to "$whole,${fraction}1",
                    "expoente" to "$whole.$fraction" + "e0", "espaco-interno" to "$whole 0,$fraction",
                    "sinal-negativo" to "-$whole,$fraction")) {
                    example("moeda-rejeita-$format-base-$cents") {
                        assertTrue(input, runCatching { MoneyRules.parseCents(input) }.exceptionOrNull() is IllegalArgumentException)
                    }
                }
            }

            // 160: contatos nos dois extremos, contenção e datas diferentes com modelo de minutos.
            for ((anchorId, anchor) in listOf(0, 125, 390, 540, 719, 895, 1030, 1095).withIndex()) {
                val duration = 25 + anchorId * 5
                val offsets = listOf(-90, -60, -45, -30, -25, -20, -10, -1, 0, 1, 5, 10,
                    duration - 1, duration, duration + 1, duration + 9, 81, 101, 121, 155)
                for ((index, offset) in offsets.withIndex()) {
                    // A margem de 100 min protege o primeiro bloco de uma hora anterior a 00h.
                    val firstStart = anchor + 100
                    val nextStart = firstStart + offset
                    val nextDuration = 10 + (anchorId * 13 + index * 7) % 75
                    val dayOffset = if (index % 6 == 4) 1L else 0L
                    val startDate = refDay.plusDays(anchorId.toLong())
                    example("conflito-dia-$anchorId-deslocamento-$offset-min-$nextDuration-outro-dia-$dayOffset") {
                        val first = Slot(startDate, time(firstStart), duration)
                        val next = Slot(startDate.plusDays(dayOffset), time(nextStart), nextDuration)
                        val occupied = BitMask(firstStart, duration)
                        assertEquals(dayOffset == 0L && (nextStart until nextStart + nextDuration).any { occupied[it] },
                            SchedulingRules.overlaps(first, next))
                    }
                }
            }

            // 160: 10 janelas de expediente x 16 configurações com duração e bloqueios diferentes.
            for (window in 0 until 10) for (pattern in 0 until 16) {
                val start = 390 + window * 17
                val end = start + 120 + window * 11
                val duration = 10 + (pattern % 8) * 13
                val limit = pattern / 2 + 1
                val date = refDay.plusDays(window.toLong())
                example("sugestoes-janela-$start-$end-duracao-$duration-bloqueios-$pattern-limite-$limit") {
                    val blocked = (0 until 3).map { i ->
                        val min = start + 9 + (pattern * (i + 3) + i * 21) % (end - start - 33)
                        val len = 10 + (pattern * 5 + i * 13) % 30
                        val day = if ((pattern + i) % 4 == 3) date.plusDays(1) else date
                        Slot(day, time(min), len)
                    }
                    val marked = BooleanArray(1440)
                    for (session in blocked.filter { it.date == date }) {
                        for (minute in session.startMinutes until session.endMinutes) marked[minute] = true
                    }
                    // Oracle by minute: sample the grid and transitions from busy to free.
                    val expected = (start..end - duration).asSequence()
                        .filter { position -> (position - start) % 30 == 0 || (position > start && marked[position - 1]) }
                        .filter { position -> (position until position + duration).all { !marked[it] } }
                        .take(limit).map(::time).toList()
                    assertEquals(expected, SchedulingRules.availableTimes(date, time(start), time(end), blocked,
                        limit = limit, durationMinutes = duration))
                }
            }

            // 120: datas iniciais espalhadas em viradas de mês, ano, semana, e fevereiro bissexto.
            val startingDates = listOf("2023-12-29", "2024-01-01", "2024-02-22", "2024-02-29",
                "2024-03-01", "2024-03-31", "2024-04-30", "2024-05-31", "2024-06-30", "2024-07-31",
                "2024-08-31", "2024-09-30", "2024-10-31", "2024-11-30", "2024-12-31").map(LocalDate::parse)
            for (day in startingDates) for (additional in listOf(0, 5, 10, 15)) for (weeks in 1..2) {
                example("recorrencia-$day-sessoes-extra-$additional-intervalo-$weeks") {
                    val expected = (0..additional).map { index ->
                        LocalDate.ofEpochDay(day.toEpochDay() + 7L * weeks * index)
                    }
                    assertEquals(expected, SchedulingRules.weeklyDates(day, additional, weeks))
                }
            }

            // 100: competência de pagamentos e status/valores pagos/atrasados (10 x 10).
            val status = listOf("REALIZADO", "FALTOU", "AGENDADO", "CONFIRMADO", "PENDENTE",
                "CANCELADO", "REMARCADO", "AGUARDANDO_REMARCACAO", "FALTOU", "REALIZADO")
            val expectedBucket = listOf(2, 2, 1, 1, 1, 0, 0, 0, 0, 2)
            for ((statusId, label) in status.withIndex()) for (condition in 0 until 10) {
                val fee = 1057L + condition * 137
                val paid = when (condition % 5) {
                    0 -> 0L; 1 -> 149L; 2 -> fee; 3 -> fee + 99; else -> fee - 1
                }
                val day = refDay.plusDays(condition.toLong())
                val receiptDay = if (condition % 2 == 0) day else day.minusDays(1)
                example("financeiro-$label-regra-$statusId-pago-$paid-dia-$day") {
                    val expectedBalance = if (paid < fee) fee - paid else 0L
                    val expected = when (expectedBucket[statusId]) {
                        2 -> FinancialSummary(if (receiptDay == day) paid else 0L, expectedBalance, expectedBalance)
                        1 -> FinancialSummary(if (receiptDay == day) paid else 0L, expectedBalance, 0L)
                        else -> FinancialSummary(if (receiptDay == day) paid else 0L, 0L, 0L)
                    }
                    val charges = listOf(FinancialCharge(day, fee, paid, label, chargeNoShow = statusId == 1),
                        FinancialCharge(day.plusDays(1), Long.MAX_VALUE, 0L, "REALIZADO"))
                    val receipts = listOf(FinancialReceipt(receiptDay, paid), FinancialReceipt(day.plusDays(2), 99L))
                    assertEquals(expected, FinancialRules.summarize(day to day, charges, receipts))
                }
            }

            // 200: 40 arranjos de cópias (quantidades e posições de erro) x 5 estados de leitura.
            val scenarios = listOf("todas-validas", "somente-primeira", "somente-intermediaria", "sem-validas",
                "alternadas")
            for (number in 1..8) for (family in 0 until 5) for (mode in scenarios) {
                val count = number + family
                example("restauracao-qtd-$count-familia-$family-grupo-$number-$mode") {
                    val dir = Files.createTempDirectory("psico-jvm-").toFile()
                    try {
                        val valid = (0 until count).map { i ->
                            when (mode) {
                                "todas-validas" -> true; "somente-primeira" -> i == 0
                                "somente-intermediaria" -> i == count / 2
                                "alternadas" -> i % 2 == 0; else -> false
                            }
                        }
                        val files = (0 until count).map { i ->
                            val timestamp = 98L + i + (family * 3)
                            File(dir, "auto_${timestamp}_fixture-$i.psa_local").apply {
                                writeText("fixture-$family-$number-$i")
                            }
                        }
                        val bytesBefore = files.map { it.readBytes().toList() }
                        val visited = mutableListOf<Int>()
                        val expectedIndex = valid.indexOfLast { it }
                        val choice = runCatching {
                            LocalBackupSelector.latestValid(files.reversed().let { if (family % 2 == 0) it else files }) { f ->
                                val index = files.indexOf(f)
                                visited += index
                                val text = f.readText()
                                if (!valid[index]) throw IOException("Falha fictícia de leitura")
                                text
                            }
                        }
                        val expectedVisits = (count - 1 downTo expectedIndex.coerceAtLeast(0)).toList()
                        assertEquals(expectedVisits, visited)
                        if (expectedIndex < 0) {
                            assertTrue(choice.exceptionOrNull() is IllegalArgumentException)
                        } else {
                            assertEquals(files[expectedIndex], choice.getOrThrow().first)
                            assertEquals("fixture-$family-$number-$expectedIndex", choice.getOrThrow().second)
                        }
                        assertEquals(bytesBefore, files.map { it.readBytes().toList() })
                    } finally {
                        dir.deleteRecursively()
                    }
                }
            }

            // 100: faltam arquivos, janela de 24h, relógio recuou e retenção após restaurar a hora.
            val ages = listOf(-DAY_MS, -1L, 0L, 1L, DAY_MS - 1, DAY_MS, DAY_MS + 1, DAY_MS * 2, 58_123L, 360_000L)
            for (i in 0 until 5) for ((n, age) in ages.withIndex()) {
                val now = referenceTime + i * 72_000_000L
                val hasFile = (i + n) % 2 == 0
                example("backup-cadencia-janela-$i-idade-$age-tem-copias-$hasFile") {
                    val recentAges = setOf(0L, 1L, DAY_MS - 1, 58_123L, 360_000L)
                    assertEquals(hasFile && age in recentAges,
                        AutoBackupCadence.canSkip(now, now - age, hasFile))
                }
            }
            for (history in 1..5) for ((n, delta) in ages.withIndex()) {
                val now = referenceTime + history * 2_000_000_000L
                val latest = now - delta
                example("backup-ordem-copias-$history-desvio-$delta-grade-$n") {
                    val old = (0 until history).map { i ->
                        File("auto_${latest - i * 1_000}_fixture-$i.psa_local")
                    }
                    val raw = AutoBackupCadence.nextFilenameTimestamp(now, old)
                    if (now > latest) assertEquals(now, raw) else assertEquals(latest + 1, raw)
                    val current = File("auto_${raw}_novo.psa_local")
                    val retained = LocalBackupSelector.newestFirst(old + current).take(5)
                    assertSame(current, retained.first())
                    assertTrue(old.none { it.name == current.name })
                }
            }
            check(cases.size == 1_000) { "A matriz deve conter 1.000 casos; encontrados ${cases.size}." }
            return cases
        }

        private fun time(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)
        private class BitMask(start: Int, duration: Int) {
            private val occupied = (start until start + duration).toSet()
            operator fun get(minute: Int): Boolean = minute in occupied
        }
    }
}
