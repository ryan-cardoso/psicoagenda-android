package br.com.psicoagenda.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CustomizeScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(Appearance.professionalName) }
    var target by remember { mutableStateOf("background") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readLimited(4 * 1024 * 1024 + 1) }
                        ?: error("Não foi possível ler a imagem.")
                }
                Appearance.saveImage(context, target, bytes)
                vm.reportMessage("Imagem personalizada salva.")
            } catch (e: Exception) { vm.reportMessage(e.message ?: "Imagem inválida.") }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        Text("Personalização", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(name, { name = it.take(90) }, label = { Text("Nome profissional/consultório") },
            modifier = Modifier.fillMaxWidth())
        Button(onClick = { Appearance.professionalName = name; Appearance.save(context); vm.reportMessage("Perfil salvo.") }) {
            Text("Salvar nome")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tema escuro", Modifier.weight(1f))
            Switch(Appearance.dark, onCheckedChange = {
                Appearance.dark = it; Appearance.save(context)
            })
        }
        Text("Paleta de cores", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ThemePaletteId.entries.forEach { palette ->
                val active = Appearance.paletteId == palette
                Card(
                    modifier = Modifier.weight(1f).clickable {
                        Appearance.paletteId = palette
                        Appearance.save(context)
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                    ),
                    border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.size(18.dp).background(Color(palette.previewArgb), CircleShape))
                            Box(Modifier.size(12.dp).background(Color(palette.previewNeutralArgb), CircleShape))
                        }
                        Text(palette.displayName, fontSize = 12.sp, maxLines = 2,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
        if (Appearance.paletteId == ThemePaletteId.INDIGO) {
            Text("Cor principal", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(0xFF5967A8, 0xFF287F73, 0xFFB05785, 0xFF7955A1, 0xFFBF7449).forEach { color ->
                    Box(Modifier.size(42.dp).background(Color(color), CircleShape)
                        .clickable { Appearance.accentArgb = color; Appearance.save(context) })
                }
            }
        } else {
            Text("A paleta Verde-Petróleo usa #0F5C5C como cor principal, com neutros sálvia/areia e " +
                "versões light e dark. A cor personalizada fica salva e volta a valer ao selecionar Índigo.",
                style = MaterialTheme.typography.bodySmall)
        }
        Text("Tamanho das letras: ${(Appearance.zoom * 100).toInt()}%")
        Slider(value = Appearance.zoom, onValueChange = { Appearance.zoom = it; Appearance.save(context) },
            valueRange = 0.9f..1.3f)
        OutlinedButton(onClick = { target = "background"; picker.launch(arrayOf("image/*")) }) {
            Text("Escolher imagem de fundo")
        }
        OutlinedButton(onClick = { target = "avatar"; picker.launch(arrayOf("image/*")) }) {
            Text("Escolher foto do perfil")
        }
        Text("Fotos são criptografadas e ficam neste aparelho. A exportação completa das preferências visuais entre aparelhos ainda requer validação.",
            style = MaterialTheme.typography.bodySmall)
    }
}

