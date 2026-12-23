package br.com.psicoagenda.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.psicoagenda.data.AppDatabase
import br.com.psicoagenda.data.AppRepository
import br.com.psicoagenda.data.AppointmentEntity
import br.com.psicoagenda.data.PatientEntity
import br.com.psicoagenda.data.PaymentEntity
import br.com.psicoagenda.data.TimeBlockEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val deviceId = application.getSharedPreferences("psicoagenda_local_preferences", 0).let { pref ->
        pref.getString("device_id", null) ?: java.util.UUID.randomUUID().toString().also {
            pref.edit().putString("device_id", it).apply()
        }
    }
    private val repository = AppRepository(AppDatabase.get(application), deviceId)
    val patients = repository.patients.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val appointments = repository.appointments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val payments = repository.payments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val expenses = repository.expenses.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notes = repository.notes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val revisions = repository.revisions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val documents = repository.documents.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val waitlist = repository.waitlist.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val closings = repository.closings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var message by mutableStateOf<String?>(null)
        private set

    init { viewModelScope.launch { repository.appointments.collect { appts ->
        try { br.com.psicoagenda.notify.ReminderScheduler.schedule(getApplication(), appts) }
        catch (_: Exception) {
            message = "Atenção: não foi possível atualizar os lembretes locais. Confira as configurações."
        }
    } } }
    val blocks = repository.blocks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun clearMessage() { message = null }
    fun reportMessage(text: String) { message = text }

    private fun action(onSuccess: () -> Unit = {}, block: suspend () -> String) {
        viewModelScope.launch {
            try {
                val successMessage = block()
                onSuccess()
                try {
                    br.com.psicoagenda.backup.AutoBackupManager.maybeBackup(getApplication(), AppDatabase.get(getApplication()))
                    message = successMessage
                } catch (_: Exception) {
                    // A gravação principal foi concluída, mas não ocultar falha do backup.
                    message = "$successMessage Atenção: cópia automática não pôde ser atualizada. " +
                        "Exporte um backup criptografado nas Configurações."
                }
            } catch (e: Exception) {
                message = "Não foi possível concluir: ${e.message ?: "erro desconhecido"}"
            }
        }
    }

    fun savePatient(id: String?, name: String, phone: String, modality: String, fee: String, onSuccess: () -> Unit,
                    email: String = "", birthDate: String = "", guardian: String = "",
                    emergencyContact: String = "", adminNotes: String = "",
                    colorArgb: Long = 0xFF5967A8) =
        action(onSuccess) {
            repository.savePatient(id, name, phone, modality, fee, email, birthDate, guardian, emergencyContact, adminNotes, colorArgb)
            "Paciente salvo neste aparelho."
        }

    fun archivePatient(id: String, onSuccess: () -> Unit) = action(onSuccess) {
        repository.archivePatient(id)
        "Paciente arquivado; o histórico foi mantido."
    }

    fun schedule(
        patientId: String, date: LocalDate, time: LocalTime, duration: Int, fee: String,
        additionalSessions: Int, onSuccess: () -> Unit, intervalWeeks: Int = 1
    ) = action(onSuccess) {
        val pref = getApplication<Application>().getSharedPreferences("psicoagenda_local_preferences", 0)
        val begin = java.time.LocalTime.parse(pref.getString("work_start", "08:00") ?: "08:00")
        val finish = java.time.LocalTime.parse(pref.getString("work_end", "19:00") ?: "19:00")
        val result = repository.schedule(patientId, date, time, duration, fee, additionalSessions, intervalWeeks, begin, finish)
        if (result.skippedDates.isEmpty()) {
            "${result.created} consulta(s) salva(s)."
        } else {
            "${result.created} salva(s); ${result.skippedDates.size} conflito(s): " +
                result.skippedDates.joinToString(", ") { it.toString() }
        }
    }

    fun editAppointment(id: String, date: LocalDate, time: LocalTime, duration: Int,
                        fee: String, futureSeries: Boolean, onSuccess: () -> Unit) = action(onSuccess) {
        val pref = getApplication<Application>().getSharedPreferences("psicoagenda_local_preferences", 0)
        val start = LocalTime.parse(pref.getString("work_start", "08:00") ?: "08:00")
        val end = LocalTime.parse(pref.getString("work_end", "19:00") ?: "19:00")
        val updated = repository.editAppointment(id, date, time, duration, fee, futureSeries, start, end)
        "$updated consulta(s) atualizada(s) sem apagar o histórico de alterações."
    }

    fun blockTime(date: LocalDate, time: LocalTime, duration: Int, reason: String, onSuccess: () -> Unit) =
        action(onSuccess) {
            repository.blockTime(date, time, duration, reason)
            "Horário bloqueado."
        }

    fun blockRange(date: LocalDate, days: Int, time: LocalTime, duration: Int, reason: String,
                   onSuccess: () -> Unit) = action(onSuccess) {
        val (created, skipped) = repository.blockRange(date, days, time, duration, reason)
        "$created bloqueio(s) criado(s), $skipped data(s) com conflito ignoradas."
    }

    fun changeStatus(id: String, status: String, onSuccess: () -> Unit) = action(onSuccess) {
        repository.changeStatus(id, status)
        "Situação atualizada."
    }

    fun registerPayment(id: String, amount: String, day: LocalDate, method: String, onSuccess: () -> Unit) =
        action(onSuccess) {
            repository.registerPayment(id, amount, day, method)
            "Pagamento registrado."
        }

    fun addExpense(date: LocalDate, amount: String, category: String, memo: String,
                   onSuccess: () -> Unit) = action(onSuccess) {
        repository.addExpense(date, amount, category, memo)
        "Despesa do consultório registrada."
    }

    fun saveClinicalNote(id: String?, patientId: String, date: LocalDate, content: String,
                         appointmentId: String? = null, onSuccess: () -> Unit) = action(onSuccess) {
        repository.saveClinicalNote(id, patientId, date, content, appointmentId)
        "Evolução salva em área clínica separada."
    }

    fun addDocument(patientId: String, name: String, mime: String, bytes: ByteArray, onSuccess: () -> Unit) = action(onSuccess) {
        repository.addDocument(patientId, name, mime, bytes)
        "Documento anexado ao banco protegido."
    }

    fun addWaiting(patientId: String, days: String, period: String, note: String, onSuccess: () -> Unit) = action(onSuccess) {
        repository.addToWaitlist(patientId, days, period, note)
        "Paciente incluído na lista de espera."
    }
    fun finishWaiting(id: String) = action { repository.finishWaiting(id); "Solicitação encerrada." }
    fun reschedule(id: String, date: LocalDate?, time: LocalTime?, onSuccess: () -> Unit) = action(onSuccess) {
        val pref = getApplication<Application>().getSharedPreferences("psicoagenda_local_preferences", 0)
        val begin = LocalTime.parse(pref.getString("work_start", "08:00") ?: "08:00")
        val finish = LocalTime.parse(pref.getString("work_end", "19:00") ?: "19:00")
        repository.reschedule(id, date, time, begin, finish)
        "Remarcação registrada; histórico preservado."
    }
    fun setNoShowCharge(id: String, value: Boolean) = action {
        repository.setNoShowCharge(id, value)
        "Cobrança por falta atualizada."
    }
    fun closeMonth(month: String) = action {
        repository.closeMonth(month)
        "Fechamento mensal gravado."
    }

    fun addDemoData() = action {
        repository.insertDemoData()
        "Três pacientes e exemplos fictícios foram inseridos."
    }
}
