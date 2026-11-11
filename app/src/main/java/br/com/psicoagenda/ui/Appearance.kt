package br.com.psicoagenda.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import br.com.psicoagenda.security.SecureVault
import java.io.File

/** Aparência é configuração local, sem dados de pacientes. Fotos ficam cifradas no app. */
object Appearance {
    var initialized by mutableStateOf(false)
    var dark by mutableStateOf(false)
    var accentArgb by mutableLongStateOf(0xFF5967A8)
    var zoom by mutableFloatStateOf(1f)
    var professionalName by mutableStateOf("Meu consultório")
    var background by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var avatar by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)

    fun load(context: Context) {
        if (initialized) return
        val p = context.getSharedPreferences("psicoagenda_appearance", Context.MODE_PRIVATE)
        dark = p.getBoolean("dark", false)
        accentArgb = p.getLong("accent", 0xFF5967A8)
        zoom = p.getFloat("zoom", 1f)
        professionalName = p.getString("professional", "Meu consultório") ?: "Meu consultório"
        // A tela de desbloqueio tambem usa o tema. Nessa fase a chave nao esta
        // liberada: fotos cifradas so devem ser abertas APOS autenticar.
        initialized = true
        if (SecureVault.isOpen()) unlockImages(context)
    }

    /** Chamado exclusivamente depois da confirmacao do cofre. */
    fun unlockImages(context: Context) {
        check(SecureVault.isOpen()) { "O cofre deve estar aberto para carregar imagens pessoais." }
        if (!initialized) load(context)
        background = image(context, "background.sec")
        avatar = image(context, "avatar.sec")
    }

    /** Limpa referencias a imagens pessoais ao bloquear a sessao. */
    fun lockImages() {
        background = null
        avatar = null
    }
    fun save(context: Context) {
        context.getSharedPreferences("psicoagenda_appearance", Context.MODE_PRIVATE).edit()
            .putBoolean("dark", dark).putLong("accent", accentArgb)
            .putFloat("zoom", zoom).putString("professional", professionalName).apply()
    }
    fun saveImage(context: Context, kind: String, bytes: ByteArray) {
        require(kind == "background" || kind == "avatar")
        require(bytes.size in 1..4 * 1024 * 1024) { "Escolha uma imagem de até 4 MB." }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("Não foi possível abrir esta imagem.")
        require(bitmap.width <= 6000 && bitmap.height <= 6000) { "Imagem grande demais." }
        val file = File(context.filesDir, "$kind.sec")
        file.writeBytes(SecureVault.sealLocalBackup(bytes))
        if (kind == "background") background = bitmap.asImageBitmap() else avatar = bitmap.asImageBitmap()
    }
    private fun image(context: Context, name: String): androidx.compose.ui.graphics.ImageBitmap? = try {
        val file = File(context.filesDir, name)
        if (!file.exists()) null else {
            val decrypted = SecureVault.openLocalBackup(file.readBytes())
            val bitmap = BitmapFactory.decodeByteArray(decrypted, 0, decrypted.size)
            decrypted.fill(0)
            bitmap?.asImageBitmap()
        }
    } catch (_: Exception) { null }
}

@Composable
fun PsicoAgendaTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    SideEffect { Appearance.load(context) }
    val accent = Color(Appearance.accentArgb.toInt())
    val scheme = if (Appearance.dark) darkColorScheme(
        primary = accent, primaryContainer = Color(0xFF343A5A), secondary = Color(0xFFAFB9DB),
        surface = Color(0xFF191C28), background = Color(0xFF10131D)
    ) else lightColorScheme(
        primary = accent, onPrimary = Color.White,
        primaryContainer = Color(0xFFE4E8FA), onPrimaryContainer = Color(0xFF293265),
        secondary = Color(0xFF647099), background = Color(0xFFF4F5FA),
        onBackground = Color(0xFF24283A), surface = Color.White,
        onSurface = Color(0xFF24283A), surfaceVariant = Color(0xFFEDEFFA),
        onSurfaceVariant = Color(0xFF626A80), error = Color(0xFFB94355)
    )
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * Appearance.zoom)) {
        MaterialTheme(colorScheme = scheme) {
            Box(Modifier.fillMaxSize()) {
                Appearance.background?.let {
                    Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop, alpha = 0.13f)
                }
                content()
            }
        }
    }
}
