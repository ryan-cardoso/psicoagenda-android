package br.com.psicoagenda.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun VaultUnlockScreen(
    alreadyCreated: Boolean,
    biometricEnabled: Boolean,
    biometricNotice: String,
    onBiometricUnlock: () -> Unit,
    onSubmit: suspend (String, Boolean) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        Card(Modifier.widthIn(max = 450.dp)) {
            Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("✿ PsicoAgenda", style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary)
                Text(if (alreadyCreated) "Desbloquear dados locais" else "Criar cofre criptografado",
                    style = MaterialTheme.typography.titleMedium)
                Text(if (alreadyCreated) "A senha protege o banco deste aparelho."
                    else "Crie uma senha forte com pelo menos 10 caracteres. A senha não pode ser recuperada.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(password, { password = it },
                    label = { Text(if (alreadyCreated) "Senha" else "Nova senha") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                if (!alreadyCreated) OutlinedTextField(repeat, { repeat = it },
                    label = { Text("Confirmar senha") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                if (biometricNotice.isNotBlank()) Text(biometricNotice,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                if (alreadyCreated && biometricEnabled) {
                    OutlinedButton(onClick = onBiometricUnlock, modifier = Modifier.fillMaxWidth(), enabled = !loading) {
                        Text("Desbloquear com biometria")
                    }
                }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
                Button(enabled = !loading && password.length >= 10 && (alreadyCreated || password == repeat),
                    modifier = Modifier.fillMaxWidth(), onClick = {
                        loading = true
                        error = ""
                        scope.launch {
                            try { onSubmit(password, !alreadyCreated); password = ""; repeat = "" }
                            catch (e: Exception) { error = e.message ?: "Não foi possível abrir o cofre." }
                            finally { loading = false }
                        }
                    }) { Text(if (loading) "Verificando..." else if (alreadyCreated) "Desbloquear" else "Criar cofre") }
                Text("O aplicativo ainda está em desenvolvimento. Não insira prontuários reais antes da validação final.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
