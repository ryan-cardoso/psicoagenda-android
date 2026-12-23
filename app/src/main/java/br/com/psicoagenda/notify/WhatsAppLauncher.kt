package br.com.psicoagenda.notify

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.time.LocalDate
import java.time.LocalTime

/**
 * Abre o link `wa.me` no aplicativo WhatsApp (ou no navegador) via Intent.
 * É o aplicativo de destino quem usa a rede; o PsicoAgenda continua sem
 * nenhuma permissão INTERNET. Retorna false quando o link ou o alvo não existem.
 */
object WhatsAppLauncher {
    fun open(context: Context, phone: String, date: String, time: String): Boolean {
        val url = runCatching {
            WhatsAppReminder.link(LocalDate.parse(date), LocalTime.parse(time), phone)
        }.getOrNull() ?: return false
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}