package testes

import br.com.psicoagenda.backup.PortableBackupCipher
import br.com.psicoagenda.backup.PortableEnvelope
import java.util.Base64

fun main() {
    val payload = ("PsicoAgenda · dados fictícios de teste sem informações clínicas reais. ").repeat(50)
        .toByteArray(Charsets.UTF_8)
    fun senha() = "senha-de-teste-para-backup-2026".toCharArray()
    var passed = 0
    fun test(label: String, block: () -> Unit) {
        block(); passed++; println("OK $passed: $label")
    }
    fun expectFailure(block: () -> Unit) {
        val result = runCatching(block)
        check(result.isFailure) { "Falha esperada não aconteceu." }
    }
    val pass = senha()
    val enc = PortableBackupCipher.encrypt(payload, pass)
    test("senha de entrada foi eliminada da memória do array") { check(pass.all { it == '\u0000' }) }
    test("o envelope tem versão e parâmetros compatíveis") {
        check(enc.version == 3 && enc.iterations == 600_000)
        check(enc.format == PortableBackupCipher.FORMAT)
    }
    val pass2 = senha()
    test("AES-GCM recupera exatamente o mesmo conteúdo") {
        check(PortableBackupCipher.decrypt(enc, pass2).contentEquals(payload))
    }
    test("senha da leitura também é zerada") { check(pass2.all { it == '\u0000' }) }
    test("senha incorreta é rejeitada") {
        expectFailure { PortableBackupCipher.decrypt(enc, "outra-senha-de-teste".toCharArray()) }
    }
    test("alteração do ciphertext é detectada pelo AES-GCM") {
        val tampered = Base64.getDecoder().decode(enc.ciphertext).also { it[it.size - 1] = (it.last().toInt() xor 3).toByte() }
        expectFailure { PortableBackupCipher.decrypt(enc.copy(ciphertext = Base64.getEncoder().encodeToString(tampered)), senha()) }
    }
    test("alteração do IV é detectada pelo AES-GCM") {
        val iv = Base64.getDecoder().decode(enc.iv).also { it[0] = (it[0].toInt() xor 7).toByte() }
        expectFailure { PortableBackupCipher.decrypt(enc.copy(iv = Base64.getEncoder().encodeToString(iv)), senha()) }
    }
    test("mudança de iterações é rejeitada") {
        expectFailure { PortableBackupCipher.decrypt(enc.copy(iterations = 10), senha()) }
    }
    test("mudança de versão é rejeitada") {
        expectFailure { PortableBackupCipher.decrypt(enc.copy(version = 4), senha()) }
    }
    test("salt inválido é rejeitado") {
        expectFailure { PortableBackupCipher.decrypt(enc.copy(salt = "abc"), senha()) }
    }
    test("senha curta é rejeitada") {
        val short = "curta".toCharArray()
        expectFailure { PortableBackupCipher.encrypt(payload, short) }
        check(short.all { it == '\u0000' })
    }
    test("arquivos vazios são rejeitados") {
        expectFailure { PortableBackupCipher.encrypt(byteArrayOf(), senha()) }
    }
    test("compatibilidade com envelope v3 da implementação anterior") {
        val oldPassword = senha()
        val oldSalt = ByteArray(16) { (it * 7 + 1).toByte() }
        val oldIv = ByteArray(12) { (it + 2).toByte() }
        val kdf = javax.crypto.spec.PBEKeySpec(oldPassword, oldSalt, 600_000, 256)
        val oldKey = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(kdf).encoded
        kdf.clearPassword(); oldPassword.fill('\u0000')
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(oldKey, "AES"),
            javax.crypto.spec.GCMParameterSpec(128, oldIv))
        cipher.updateAAD("PSICOAGENDA|3|600000".toByteArray())
        val oldEncrypted = cipher.doFinal(payload)
        oldKey.fill(0)
        val b64 = Base64.getEncoder()
        val old = PortableEnvelope("psicoagenda-portable-encrypted", 3, 600_000,
            b64.encodeToString(oldSalt), b64.encodeToString(oldIv), b64.encodeToString(oldEncrypted))
        check(PortableBackupCipher.decrypt(old, senha()).contentEquals(payload))
    }
    println("PASSOU: $passed testes reais de criptografia do backup portátil.")
}
