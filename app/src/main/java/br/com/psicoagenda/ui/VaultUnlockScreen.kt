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
import br.com.psicoagenda.security.UnlockCooldownException
import br.com.psicoagenda.security.UnlockCooldownPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VaultUnlockScreen(
    alreadyCreated: Boolean,
    biometricEnabled: Boolean,
    biometricNotice: String,
    initialCooldownMs: Long = 0L,
    onBiometricUnlock: () -> Unit,
    onSubmit: suspend (String, Boolean) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var remainingCooldownMs by remember(alreadyCreated, initialCooldownMs) {
        mutableLongStateOf(if (alreadyCreated) initialCooldownMs.coerceAtLeast(0L) else 0L)
    }
    val scope = rememberCoroutineScope()

    LaunchedEffect(remainingCooldownMs > 0L) {
        while (remainingCooldownMs > 0L) {
            val waitMs = minOf(1000L, remainingCooldownMs)
            delay(waitMs)
            remainingCooldownMs = (remainingCooldownMs - waitMs).coerceAtLeast(0L)
        }
    }
    val cooldownSeconds = UnlockCooldownPolicy.formatRemainingSeconds(remainingCooldownMs)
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
                if (cooldownSeconds > 0L) {
                    Text(
                        "Muitas tentativas. Aguarde ${cooldownSeconds}s para tentar novamente.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else if (error.isNotBlank()) {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Button(
                    enabled = !loading && cooldownSeconds == 0L && password.length >= 10 && (alreadyCreated || password == repeat),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        loading = true
                        error = ""
                        scope.launch {
                            try {
                                onSubmit(password, !alreadyCreated)
                                password = ""
                                repeat = ""
                                remainingCooldownMs = 0L
                            } catch (e: UnlockCooldownException) {
                                remainingCooldownMs = e.remainingMs
                                error = ""
                            } catch (e: Exception) {
                                error = e.message ?: "Não foi possível abrir o cofre."
                            } finally {
                                loading = false
                            }
                        }
                    }
                ) {
                    Text(
                        when {
                            loading -> "Verificando..."
                            cooldownSeconds > 0L -> "Aguarde ${cooldownSeconds}s"
                            alreadyCreated -> "Desbloquear"
                            else -> "Criar cofre"
                        }
                    )
                }
                Text("O aplicativo ainda está em desenvolvimento. Não insira prontuários reais antes da validação final.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
