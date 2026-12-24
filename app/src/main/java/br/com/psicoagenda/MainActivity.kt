package br.com.psicoagenda

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.psicoagenda.data.AppDatabase
import br.com.psicoagenda.backup.AutoBackupManager
import android.widget.Toast
import br.com.psicoagenda.security.BiometricVault
import br.com.psicoagenda.security.SecureVault
import br.com.psicoagenda.security.LockPolicy
import br.com.psicoagenda.ui.MainViewModel
import br.com.psicoagenda.ui.Appearance
import br.com.psicoagenda.ui.DiscreetSettings
import br.com.psicoagenda.ui.PsicoAgendaApp
import br.com.psicoagenda.ui.PsicoAgendaTheme
import br.com.psicoagenda.ui.VaultUnlockScreen
import javax.crypto.Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private var backgroundAtElapsed = -1L
    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleTimeout = LockPolicy.TIMEOUT_MS
    private var authenticated by mutableStateOf(false)
    private var vaultConfigured by mutableStateOf(false)
    private var biometricsEnabled by mutableStateOf(false)
    private var biometricNotice by mutableStateOf("")
    private var unlockCooldownMs by mutableLongStateOf(0L)
    private val idleLock = Runnable {
        if (authenticated && SecureVault.isOpen() && !isFinishing) lockNow()
    }

    private fun resetIdleTimer() {
        idleHandler.removeCallbacks(idleLock)
        if (authenticated && SecureVault.isOpen()) idleHandler.postDelayed(idleLock, idleTimeout)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        resetIdleTimer()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Nunca herdar uma chave SQLCipher de outra instancia da Activity.
        // Rotação, recriação de tela e retorno por navegação devem exigir
        // um novo desbloqueio, mesmo se a chave ainda estiver na memória.
        if (SecureVault.isOpen()) {
            // recreate() preserva ViewModels. Cancelar observações e descartar
            // repositórios da sessão ANTES de fechar o banco que eles acessam.
            viewModelStore.clear()
            Appearance.lockImages()
            AppDatabase.lockAndClose()
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        biometricsEnabled = BiometricVault.enabled(applicationContext)
        vaultConfigured = SecureVault.isConfigured(applicationContext)
        unlockCooldownMs = if (vaultConfigured) SecureVault.remainingUnlockCooldownMs(applicationContext) else 0L
        // O Modo Discreto é carregado antes do primeiro quadro: com ele ativo,
        // o nome real de paciente não chega a aparecer em nenhuma tela.
        DiscreetSettings.load(applicationContext)
        enableEdgeToEdge()
        setContent {
            PsicoAgendaTheme {
                if (authenticated && SecureVault.isOpen()) {
                    val vm: MainViewModel = viewModel()
                    PsicoAgendaApp(
                        vm = vm, onLock = { lockNow() },
                        biometricsAvailable = BiometricVault.available(this@MainActivity),
                        biometricsEnabled = biometricsEnabled,
                        biometricNotice = biometricNotice,
                        onToggleBiometrics = { toggleBiometrics() }
                    )
                } else {
                    VaultUnlockScreen(
                        alreadyCreated = vaultConfigured,
                        biometricEnabled = biometricsEnabled,
                        biometricNotice = biometricNotice,
                        initialCooldownMs = unlockCooldownMs,
                        onBiometricUnlock = { unlockWithBiometrics() },
                        onSubmit = { password, create ->
                            try {
                                withContext(Dispatchers.IO) {
                                    if (create) SecureVault.configure(applicationContext, password.toCharArray())
                                    else SecureVault.unlock(applicationContext, password.toCharArray())
                                    verifyDatabaseOpen()
                                }
                                vaultConfigured = true
                                enterUnlockedApp()
                            } catch (e: Exception) {
                                // A chave é gravada antes da abertura do banco. Se a primeira
                                // tentativa falhar, a tela DEVE mudar para 'Desbloquear',
                                // permitindo recuperar a tentativa com a mesma senha.
                                vaultConfigured = SecureVault.isConfigured(applicationContext)
                                AppDatabase.lockAndClose()
                                throw e
                            }
                        }
                    )
                }
            }
        }
    }

    /** A chave em memória só libera as telas após abrir de fato o SQLCipher. */
    private fun verifyDatabaseOpen() {
        AppDatabase.get(applicationContext).openHelper.readableDatabase
            .query("SELECT name FROM sqlite_master LIMIT 1").use { it.moveToFirst() }
    }

    private fun enterUnlockedApp() {
        biometricNotice = ""
        unlockCooldownMs = 0L
        // As fotos pessoais sao cifradas com uma chave do dispositivo.
        // O tema inicia antes da senha, portanto o carregamento so pode ocorrer aqui.
        Appearance.unlockImages(applicationContext)
        authenticated = true
        resetIdleTimer()
        // Backup automatico também ao ABRIR o app, mesmo sem modificar uma consulta.
        // É local ao aparelho e não substitui o backup portátil exportado.
        lifecycleScope.launch {
            try { AutoBackupManager.maybeBackup(applicationContext, AppDatabase.get(applicationContext)) }
            catch (_: Exception) {
                biometricNotice = "Atenção: a cópia automática local não foi atualizada. Exporte um backup criptografado."
                Toast.makeText(this@MainActivity, "Falha no backup automático local.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun biometricPrompt(title: String, cipher: Cipher, onSuccess: (Cipher) -> Unit) {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val authenticatedCipher = result.cryptoObject?.cipher
                if (authenticatedCipher == null) {
                    biometricNotice = "Autenticação sem operação criptográfica. Use a senha."
                    return
                }
                try { onSuccess(authenticatedCipher) }
                catch (_: Exception) {
                    biometricNotice = "Falha na chave biométrica. Use a senha do aplicativo."
                }
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                // Cancelamento não bloqueia a alternativa por senha.
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_CANCELED) {
                    biometricNotice = "Biometria indisponível: $errString. Use a senha."
                }
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("PsicoAgenda · autenticação local do aparelho")
            .setNegativeButtonText("Usar senha")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    private fun toggleBiometrics() {
        biometricNotice = ""
        if (!authenticated || !SecureVault.isOpen()) {
            biometricNotice = "Desbloqueie primeiro com sua senha."
            return
        }
        try {
            if (biometricsEnabled) {
                BiometricVault.disable(applicationContext)
                biometricsEnabled = false
                biometricNotice = "Desbloqueio biométrico desativado neste aparelho."
            } else {
                val cipher = BiometricVault.prepareEnrollment(applicationContext)
                biometricPrompt("Ativar biometria", cipher) { verified ->
                    BiometricVault.finishEnrollment(applicationContext, verified)
                    biometricsEnabled = true
                    biometricNotice = "Biometria ativada. Sua senha continua válida."
                }
            }
        } catch (_: Exception) {
            biometricNotice = "Não foi possível alterar a biometria. Verifique as configurações do Android."
        }
    }

    private fun unlockWithBiometrics() {
        biometricNotice = ""
        try {
            val cipher = BiometricVault.prepareUnlock(applicationContext)
            biometricPrompt("Desbloquear PsicoAgenda", cipher) { verified ->
                lifecycleScope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            BiometricVault.finishUnlock(applicationContext, verified)
                            verifyDatabaseOpen()
                        }
                        enterUnlockedApp()
                    } catch (_: Exception) {
                        AppDatabase.lockAndClose()
                        biometricNotice = "Não foi possível abrir o cofre por biometria. Use sua senha."
                    }
                }
            }
        } catch (_: Exception) {
            biometricNotice = "Biometria não disponível ou chave invalidada. Use sua senha."
        }
    }

    private fun lockNow() {
        idleHandler.removeCallbacks(idleLock)
        viewModelStore.clear()
        Appearance.lockImages()
        AppDatabase.lockAndClose()
        authenticated = false
        recreate() // Os ViewModels da sessão já foram descartados explicitamente.
    }

    override fun onStop() {
        idleHandler.removeCallbacks(idleLock)
        backgroundAtElapsed = SystemClock.elapsedRealtime()
        super.onStop()
    }
    override fun onStart() {
        super.onStart()
        if (SecureVault.isOpen() && LockPolicy.shouldLock(backgroundAtElapsed, SystemClock.elapsedRealtime())) {
            lockNow()
        }
        if (vaultConfigured && !SecureVault.isOpen()) {
            unlockCooldownMs = SecureVault.remainingUnlockCooldownMs(applicationContext)
        }
        backgroundAtElapsed = -1L
        resetIdleTimer()
    }
    override fun onDestroy() {
        idleHandler.removeCallbacks(idleLock)
        super.onDestroy()
    }
}

