package br.com.psicoagenda.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Via OPCIONAL de desbloqueio: uma segunda cópia da chave SQLCipher é cifrada por
 * uma chave Android Keystore que exige BIOMETRIA FORTE em CADA operação.
 *
 * Nunca armazenar a senha da usuária, nunca usar biometria fraca e nunca abrir o
 * banco quando o prompt foi cancelado. A senha normal permanece sempre disponível.
 * Biometria só é ativada DEPOIS que a usuária desbloqueou com a senha principal.
 */
object BiometricVault {
    private const val PREFS = "psicoagenda_biometric_v1"
    private const val ALIAS = "psicoagenda_biometric_auth_per_use_v1"
    private const val FIELD_IV = "iv"
    private const val FIELD_WRAPPED = "wrapped"

    fun available(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        ) == BiometricManager.BIOMETRIC_SUCCESS

    fun enabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.contains(FIELD_IV) && prefs.contains(FIELD_WRAPPED)
    }

    /** A UI deve passar esta operação para BiometricPrompt(CryptoObject). */
    fun prepareEnrollment(context: Context): Cipher {
        require(SecureVault.isOpen()) { "Desbloqueie com a senha antes de ativar a biometria." }
        require(available(context)) { "Biometria forte indisponível neste aparelho." }
        deleteKey() // nunca reusar uma chave anterior de uma tentativa cancelada
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val builder = KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            // Compatibilidade para Android 8–10: cada operação exige biometria.
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }
        keyGenerator.init(builder.build())
        val key = keyGenerator.generateKey()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key)
        }
    }

    /** Só chamar DEPOIS de onAuthenticationSucceeded do prompt oficial. */
    fun finishEnrollment(context: Context, authenticatedCipher: Cipher) {
        require(SecureVault.isOpen()) { "Cofre bloqueado." }
        val dbKey = SecureVault.sessionPassphrase()
        try {
            val wrapped = authenticatedCipher.doFinal(dbKey)
            check(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(FIELD_IV, encode(authenticatedCipher.iv))
                .putString(FIELD_WRAPPED, encode(wrapped))
                .commit()) { "Não foi possível gravar o acesso biométrico." }
        } finally { dbKey.fill(0) }
    }

    fun prepareUnlock(context: Context): Cipher {
        require(enabled(context)) { "Biometria não ativada. Use sua senha." }
        require(available(context)) { "Biometria indisponível. Use sua senha." }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val iv = decode(prefs.getString(FIELD_IV, null) ?: error("IV ausente."))
        require(iv.size == 12) { "Configuração biométrica inválida." }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key() ?: error("Chave biométrica perdida. Use sua senha."),
                GCMParameterSpec(128, iv))
        }
    }

    /** Só chamar DEPOIS de onAuthenticationSucceeded do prompt oficial. */
    fun finishUnlock(context: Context, authenticatedCipher: Cipher) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wrapped = decode(prefs.getString(FIELD_WRAPPED, null) ?: error("Chave ausente."))
        val dbKey = authenticatedCipher.doFinal(wrapped)
        try {
            require(dbKey.size == 32) { "Chave do banco inválida." }
            SecureVault.openFromAuthenticatedBiometric(dbKey)
        } finally { dbKey.fill(0) }
    }

    fun disable(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        deleteKey()
    }

    private fun key(): SecretKey? =
        (KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(ALIAS, null) as? SecretKey)

    private fun deleteKey() {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
    }
    private fun encode(data: ByteArray): String = Base64.encodeToString(data, Base64.NO_WRAP)
    private fun decode(data: String): ByteArray = Base64.decode(data, Base64.NO_WRAP)
}
