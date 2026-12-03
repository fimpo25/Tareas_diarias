package com.tareas.diarias.ui.team

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.tareas.diarias.data.FirebaseConfig
import com.tareas.diarias.data.LinkCode
import com.tareas.diarias.ui.SectionTitle
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.update.UpdateManager
import kotlinx.coroutines.launch

private fun qrBitmap(text: String): ImageBitmap {
    val matrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L),
    )
    val w = matrix.width
    val h = matrix.height
    val pixels = IntArray(w * h) { i -> if (matrix.get(i % w, i / w)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun copy(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("Tareas Diarias", text))
    Toast.makeText(context, "Copiado", Toast.LENGTH_SHORT).show()
}

private fun pasteText(context: Context): String =
    context.getSystemService(ClipboardManager::class.java).primaryClip
        ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""

@Composable
private fun BackScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { content() }
    }
}

// ============================================================== Mostrar QR

@Composable
fun ShareScreen(onBack: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val code = remember { c.repo.linkCode()?.encode() }

    BackScaffold("Vincular otro teléfono", onBack) {
        if (code == null) {
            Text("No hay un grupo activo.")
            return@BackScaffold
        }
        val qr = remember(code) { qrBitmap(code) }
        Text(
            "En el otro teléfono: instalá Tareas Diarias, andá a Equipo → «Unirme con un código o QR» y escaneá este código.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = BitmapPainter(qr, filterQuality = FilterQuality.None),
                contentDescription = "Código QR del grupo",
                modifier = Modifier.size(260.dp),
            )
        }
        Text(
            "¿Está lejos? Mandale el código por WhatsApp: en su teléfono lo copia y lo pega en «Unirme».",
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = {
                val text = "Sumate a mi grupo de Tareas Diarias.\n\n" +
                    "1) Instalá la app: ${UpdateManager.RELEASES_PAGE}/latest\n" +
                    "2) Abrila, andá a Equipo → «Unirme con un código o QR» → Pegar.\n\n$code"
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Compartir código"))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Share, null)
            Spacer(Modifier.width(8.dp))
            Text("Compartir código")
        }
        OutlinedButton(onClick = { copy(context, code) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.ContentCopy, null)
            Spacer(Modifier.width(8.dp))
            Text("Copiar código")
        }
        Text(
            "Cualquiera que tenga este código puede ver y editar las tareas del grupo: compartilo sólo con quienes quieras sumar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ============================================================== Unirme

@Composable
fun JoinScreen(onBack: () -> Unit, onJoined: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun tryJoin(raw: String) {
        val code = try {
            LinkCode.decode(raw)
        } catch (e: Exception) {
            error = "El código no es válido. Copialo completo (empieza con ${LinkCode.PREFIX})."
            return
        }
        error = null
        scope.launch {
            c.repo.joinGroup(code)
            onJoined()
        }
    }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { text = it; tryJoin(it) }
    }

    BackScaffold("Unirme a un grupo", onBack) {
        Button(
            onClick = {
                scanner.launch(
                    ScanOptions()
                        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt("Apuntá al QR del otro teléfono")
                        .setBeepEnabled(false)
                        .setOrientationLocked(false),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.QrCodeScanner, null)
            Spacer(Modifier.width(8.dp))
            Text("Escanear QR")
        }
        SectionTitle("O pegá el código que te mandaron")
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; error = null },
            label = { Text("Código") },
            minLines = 3,
            isError = error != null,
            supportingText = if (error != null) { { Text(error ?: "") } } else null,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                IconButton(onClick = { text = pasteText(context); error = null }) {
                    Icon(Icons.Default.ContentPaste, "Pegar")
                }
            },
        )
        Button(onClick = { tryJoin(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text("Unirme")
        }
        Text(
            "Después vas a elegir quién sos dentro del grupo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ============================================================== Servidor (Firebase)

const val FIRESTORE_RULES = """rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /groups/{groupId}/{coll}/{docId} {
      allow read, write: if request.auth != null;
    }
  }
}"""

@Composable
fun SyncSetupScreen(onBack: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val config by c.prefs.config.collectAsStateWithLifecycle()
    val groupId by c.prefs.groupId.collectAsStateWithLifecycle()
    var pasted by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    fun applyJson(json: String) {
        try {
            val cfg = FirebaseConfig.fromGoogleServicesJson(json)
            c.prefs.setConfig(cfg)
            c.sync.restart()
            pasted = ""
            message = "Listo: proyecto «${cfg.projectId}» configurado."
            // Confirmación visible aunque la pantalla esté desplazada, y vuelta a Equipo.
            Toast.makeText(context, "Servidor configurado: ${cfg.projectId}", Toast.LENGTH_LONG).show()
            onBack()
        } catch (e: Exception) {
            val err = "No se pudo leer el archivo: ${e.message ?: "formato inválido"}"
            message = err
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
            }.getOrNull()
            if (text == null) {
                message = "No se pudo abrir el archivo."
                Toast.makeText(context, "No se pudo abrir el archivo.", Toast.LENGTH_LONG).show()
            } else {
                applyJson(text)
            }
        }
    }

    BackScaffold("Servidor de sincronización", onBack) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (config != null) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (config != null) {
                    Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    config?.let { "Configurado: proyecto «${it.projectId}»" } ?: "Sin configurar",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold) }

        Text(
            "Los teléfonos se sincronizan a través de un proyecto gratuito de Firebase (Google). " +
                "Se configura una sola vez, en el teléfono que crea el grupo: los demás reciben la configuración dentro del QR.",
            style = MaterialTheme.typography.bodyMedium,
        )

        SectionTitle("Pasos (desde la compu es más cómodo)")
        val steps = listOf(
            "Entrá a console.firebase.google.com con tu cuenta de Google y creá un proyecto (podés desactivar Analytics).",
            "Compilación → Firestore Database → Crear base de datos (modo producción; ubicación southamerica-east1).",
            "En Firestore → Reglas, reemplazá todo por las reglas de abajo y tocá Publicar.",
            "Compilación → Authentication → Comenzar → Método de acceso → Anónimo → Habilitar.",
            "Configuración del proyecto (engranaje) → Agregar app → Android. Nombre del paquete: com.tareas.diarias → Registrar → Descargar google-services.json.",
            "Pasá ese archivo al teléfono (Drive, WhatsApp, mail) y elegilo acá abajo, o pegá su contenido.",
        )
        steps.forEachIndexed { i, s ->
            Row {
                Text("${i + 1}.", fontWeight = FontWeight.SemiBold, modifier = Modifier.width(24.dp))
                Text(s, style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionTitle("Reglas de Firestore")
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
            modifier = Modifier.fillMaxWidth(),
        ) {
            SelectionContainer {
                Text(
                    FIRESTORE_RULES,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        TextButton(onClick = { copy(context, FIRESTORE_RULES) }) {
            Icon(Icons.Default.ContentCopy, null)
            Spacer(Modifier.width(6.dp))
            Text("Copiar reglas")
        }

        SectionTitle("Cargar google-services.json")
        Button(onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.FileOpen, null)
            Spacer(Modifier.width(8.dp))
            Text("Elegir archivo")
        }
        OutlinedTextField(
            value = pasted,
            onValueChange = { pasted = it },
            label = { Text("…o pegá el contenido del archivo") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = { applyJson(pasted) }, enabled = pasted.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text("Usar texto pegado")
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold) }
        if (config != null && groupId == null) {
            TextButton(onClick = { c.prefs.setConfig(null); c.sync.restart(); message = "Configuración borrada." }) {
                Text("Borrar configuración", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
