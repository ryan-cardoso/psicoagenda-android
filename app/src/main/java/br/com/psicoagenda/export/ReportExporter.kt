package br.com.psicoagenda.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import br.com.psicoagenda.data.AppointmentEntity
import br.com.psicoagenda.data.PatientEntity
import br.com.psicoagenda.domain.MoneyRules
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/** Exportação administrativa. Nunca insere anotações clínicas em relatórios financeiros. */
object ReportExporter {
    private fun csvValue(raw: String): String {
        val safe = if (Regex("^[=+@\\-\\t\\r]").containsMatchIn(raw.trimStart())) "'" + raw else raw
        return "\"${safe.replace("\"", "\"\"")}\""
    }
    fun csv(appts: List<AppointmentEntity>, patients: Map<String, PatientEntity>, paid: Map<String, Long>): String = buildString {
        append("\uFEFF") // BOM facilita abrir em Excel pt-BR sem caracteres quebrados.
        appendLine("Data;Horário;Paciente;Status;Valor;Recebido;Saldo")
        appts.sortedWith(compareBy<AppointmentEntity> { it.date }.thenBy { it.time }).forEach { ap ->
            val received = paid[ap.id] ?: 0L
            val values = listOf(ap.date, ap.time, patients[ap.patientId]?.name ?: "Paciente removido",
                ap.status, "${ap.feeCents / 100}.${(ap.feeCents % 100).toString().padStart(2,'0')}",
                "${received / 100}.${(received % 100).toString().padStart(2,'0')}",
                "${(ap.feeCents - received).coerceAtLeast(0L) / 100}.${((ap.feeCents - received).coerceAtLeast(0L) % 100).toString().padStart(2,'0')}")
            appendLine(values.joinToString(";") { csvValue(it) })
        }
    }

    fun pdf(month: String, appointments: List<AppointmentEntity>, patients: Map<String, PatientEntity>,
            receivedCents: Long, dueCents: Long, target: OutputStream) {
        val document = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(36, 40, 58); textSize = 12f }
        var page = 0
        var y = 0f
        var canvas: android.graphics.Canvas? = null
        var current: PdfDocument.Page? = null
        fun startPage() {
            current?.let { document.finishPage(it) }
            page++
            val p = document.startPage(PdfDocument.PageInfo.Builder(595, 842, page).create())
            current = p
            canvas = p.canvas
            canvas!!.drawColor(Color.WHITE)
            y = 45f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 20f
            canvas!!.drawText("PsicoAgenda - Relatório administrativo", 35f, y, paint)
            y += 32f
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 11f
            canvas!!.drawText("Mês: $month   |   Página: $page", 35f, y, paint)
            y += 24f
        }
        startPage()
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas!!.drawText("Recebido: ${MoneyRules.formatCents(receivedCents)}", 35f, y, paint); y += 19f
        canvas!!.drawText("Pendente (consultas realizadas): ${MoneyRules.formatCents(dueCents)}", 35f, y, paint); y += 28f
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 10f
        appointments.sortedWith(compareBy<AppointmentEntity> { it.date }.thenBy { it.time }).forEach { ap ->
            if (y > 780f) startPage()
            val name = (patients[ap.patientId]?.name ?: "Paciente removido").take(28)
            val entry = "${ap.date}  ${ap.time}  ${name.padEnd(28)}  ${ap.status.take(11)}  ${MoneyRules.formatCents(ap.feeCents)}"
            canvas!!.drawText(entry.take(94), 35f, y, paint)
            y += 17f
        }
        current?.let { document.finishPage(it) }
        try { document.writeTo(target) } finally { document.close() }
    }
}
