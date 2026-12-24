package br.com.psicoagenda.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A chave SQLCipher é aleatória e permanece cifrada com SENHA + Android Keystore. */
object SecureVault {
    private const val FILE = "psicoagenda_vault_header_v1"
    private const val KEY_ALIAS = "psicoagenda_device_key_v1"
    private const val KEY_FAILED_ATTEMPTS = "unlock_failed_attempts"
    private const val KEY_COOLDOWN_UNTIL_MS = "unlock_cooldown_until_ms"
    private const val ITERATIONS = 600_000
    private val unlockMutex = Mutex()
    @Volatile private var currentPassphrase: ByteArray? = null

    fun isConfigured(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).contains("wrapped")
    fun isOpen(): Boolean = currentPassphrase != null
    fun sessionPassphrase(): ByteArray = currentPassphrase?.clone() ?: error("Cofre bloqueado.")

    fun remainingUnlockCooldownMs(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return UnlockCooldownPolicy.remainingCooldownMs(readUnlockState(prefs), nowMs)
    }

    suspend fun configure(context: Context, password: CharArray) = withContext(Dispatchers.Default) {
        require(!isConfigured(context)) { "O cofre já foi criado." }
        require(password.size >= 10) { "Crie uma senha de pelo menos 10 caracteres." }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val dbKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val derived = derive(password, salt)
        try {
            val userCipher = seal(derived, dbKey)
            val deviceCipher = seal(deviceKey(), userCipher)
            val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            p.putString("salt", b64(salt))
            p.putString("wrapped", b64(deviceCipher))
            check(p.commit()) { "Falha ao proteger chave do banco." }
            currentPassphrase = dbKey.clone()
        } finally {
            derived.encoded.fill(0)
            dbKey.fill(0)
            password.fill('\u0000')
        }
    }

    suspend fun unlock(context: Context, password: CharArray) = withContext(Dispatchers.Default) {
        unlockMutex.withLock {
            val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val state = readUnlockState(p)
            val remainingMs = UnlockCooldownPolicy.remainingCooldownMs(state, System.currentTimeMillis())
            if (remainingMs > 0L) {
                password.fill('\u0000')
                val seconds = UnlockCooldownPolicy.formatRemainingSeconds(remainingMs)
                throw UnlockCooldownException(
                    remainingMs,
                    "Muitas tentativas. Aguarde ${seconds}s para tentar novamente."
                )
            }
            val saltB64 = p.getString("salt", null)
            val wrappedB64 = p.getString("wrapped", null)
            if (saltB64 == null || wrappedB64 == null) {
                password.fill('\u0000')
                error("Cofre não configurado.")
            }
            val salt = decode(saltB64)
            val wrapped = decode(wrappedB64)
            val derived = derive(password, salt)
            val key: ByteArray
            try {
                val userCipher = unseal(deviceKey(), wrapped)
                key = unseal(derived, userCipher)
                require(key.size == 32) { "Chave do banco inválida." }
            } catch (e: Exception) {
                val failedAtMs = System.currentTimeMillis()
                val updated = UnlockCooldownPolicy.recordFailure(state, failedAtMs)
                persistUnlockState(p, updated)
                val newRemaining = UnlockCooldownPolicy.remainingCooldownMs(updated, failedAtMs)
                if (newRemaining > 0L) {
                    val seconds = UnlockCooldownPolicy.formatRemainingSeconds(newRemaining)
                    throw UnlockCooldownException(
                        newRemaining,
                        "Senha incorreta. Aguarde ${seconds}s para tentar novamente."
                    )
                }
                throw IllegalArgumentException("Senha incorreta ou cofre inválido.")
            } finally {
                derived.encoded.fill(0)
                password.fill('\u0000')
            }
            currentPassphrase?.fill(0)
            currentPassphrase = key
            persistUnlockState(p, UnlockCooldownPolicy.reset())
        }
    }

    /** Aceita apenas a chave descriptografada por uma operação Keystore autenticada. */
    internal fun openFromAuthenticatedBiometric(dbKey: ByteArray) {
        require(dbKey.size == 32) { "Chave de banco inválida." }
        currentPassphrase?.fill(0)
        currentPassphrase = dbKey.clone()
    }

    // Cópias locais exigem SEMPRE o cabeçalho PSL2 e dupla proteção:
    // chave do cofre desbloqueado + chave Android Keystore (sem downgrade legado).
    fun sealLocalBackup(plain: ByteArray): ByteArray {
        val keyBytes = sessionPassphrase() // falha se o cofre estiver bloqueado
        try {
            val inner = seal(SecretKeySpec(keyBytes, "AES"), plain)
            try {
                val deviceCiphertext = seal(deviceKey(), inner)
                return try {
                    LocalBackupFormat.wrapV2(deviceCiphertext)
                } finally {
                    deviceCiphertext.fill(0)
                }
            } finally {
                inner.fill(0)
            }
        } finally {
            keyBytes.fill(0)
        }
    }

    fun openLocalBackup(encrypted: ByteArray): ByteArray {
        val keyBytes = sessionPassphrase() // falha se o cofre estiver bloqueado
        try {
            val deviceCiphertext = LocalBackupFormat.requireV2Payload(encrypted)
            try {
                val inner = unseal(deviceKey(), deviceCiphertext)
                try {
                    return unseal(SecretKeySpec(keyBytes, "AES"), inner)
                } finally {
                    inner.fill(0)
                }
            } finally {
                deviceCiphertext.fill(0)
            }
        } finally {
            keyBytes.fill(0)
        }
    }

    /**
     * Apenas horários/códigos opacos de lembretes, SEM nome nem prontuário.
     * O Android precisa ler este pequeno plano após reiniciar, sem pedir senha.
     * Nunca usar essas funções para pacientes, prontuários, fotos ou backups.
     */
    fun sealBootReminderPlan(plain: ByteArray): ByteArray = seal(deviceKey(), plain)
    fun openBootReminderPlan(encrypted: ByteArray): ByteArray = unseal(deviceKey(), encrypted)

    fun lock() {
        currentPassphrase?.fill(0)
        currentPassphrase = null
    }

    private fun derive(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") }
        finally { spec.clearPassword(); password.fill('\u0000') }
    }

    private fun deviceKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun seal(key: SecretKey, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(plain)
    }
    private fun unseal(key: SecretKey, data: ByteArray): ByteArray {
        require(data.size > 28) { "Arquivo inválido." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data.copyOfRange(0, 12)))
        return cipher.doFinal(data.copyOfRange(12, data.size))
    }
    private fun readUnlockState(prefs: SharedPreferences): UnlockCooldownPolicy.State =
        UnlockCooldownPolicy.State(
            failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0),
            cooldownUntilMs = prefs.getLong(KEY_COOLDOWN_UNTIL_MS, 0L)
        )

    private fun persistUnlockState(prefs: SharedPreferences, state: UnlockCooldownPolicy.State) {
        // Nunca remove salt/wrapped: altera apenas contador e prazo de espera.
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, state.failedAttempts)
            .putLong(KEY_COOLDOWN_UNTIL_MS, state.cooldownUntilMs)
            .commit()
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
}
