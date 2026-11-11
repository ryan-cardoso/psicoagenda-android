package br.com.psicoagenda.security

import android.content.Context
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
import kotlinx.coroutines.withContext

/** A chave SQLCipher é aleatória e permanece cifrada com SENHA + Android Keystore. */
object SecureVault {
    private const val FILE = "psicoagenda_vault_header_v1"
    private const val KEY_ALIAS = "psicoagenda_device_key_v1"
    private const val ITERATIONS = 600_000
    @Volatile private var currentPassphrase: ByteArray? = null

    fun isConfigured(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).contains("wrapped")
    fun isOpen(): Boolean = currentPassphrase != null
    fun sessionPassphrase(): ByteArray = currentPassphrase?.clone() ?: error("Cofre bloqueado.")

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
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val salt = decode(p.getString("salt", null) ?: error("Cofre não configurado."))
        val wrapped = decode(p.getString("wrapped", null) ?: error("Cofre não configurado."))
        val derived = derive(password, salt)
        try {
            val userCipher = unseal(deviceKey(), wrapped)
            val key = unseal(derived, userCipher)
            require(key.size == 32) { "Chave do banco inválida." }
            currentPassphrase?.fill(0)
            currentPassphrase = key
        } catch (e: Exception) {
            throw IllegalArgumentException("Senha incorreta ou cofre inválido.")
        } finally {
            derived.encoded.fill(0)
            password.fill('\u0000')
        }
    }

    /** Aceita apenas a chave descriptografada por uma operação Keystore autenticada. */
    internal fun openFromAuthenticatedBiometric(dbKey: ByteArray) {
        require(dbKey.size == 32) { "Chave de banco inválida." }
        currentPassphrase?.fill(0)
        currentPassphrase = dbKey.clone()
    }

    fun sealLocalBackup(plain: ByteArray): ByteArray = seal(deviceKey(), plain)
    fun openLocalBackup(encrypted: ByteArray): ByteArray = unseal(deviceKey(), encrypted)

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
    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
}
