package br.com.psicoagenda.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.psicoagenda.domain.DiscreetMode

/**
 * Modo Discreto: preferência local de privacidade gravada no mesmo mecanismo
 * das demais preferências do app (SharedPreferences "psicoagenda_local_preferences").
 *
 * Atua somente na exibição dos nomes em tela. Nunca altera o banco Room, a
 * busca, o backup .psa nem a sincronização Nearby. As notificações já são
 * anônimas por projeto e o recibo/exportações mantêm o nome real quando o
 * usuário os solicita explicitamente.
 */
object DiscreetSettings {
    private const val PREFS = "psicoagenda_local_preferences"
    private const val KEY = "discreet_mode"
    private var initialized = false

    /** Estado observável da preferência; a UI recompõe ao alternar. */
    var enabled by mutableStateOf(false)
        private set

    /** Carrega a preferência uma única vez; padrão é desligado. */
    fun load(context: Context) {
        if (initialized) return
        initialized = true
        enabled = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY, false)
    }

    /** Alterna e persiste a preferência local. */
    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY, value).apply()
    }

    /**
     * Nome a exibir para um paciente conforme o modo atual. Delega ao helper
     * puro [DiscreetMode]; `realName` nulo ocorre para paciente ausente da
     * lista local (ex.: arquivado ou removido pela sincronização).
     */
    fun nameFor(patientId: String, realName: String?): String =
        DiscreetMode.displayName(patientId, realName, enabled)
}