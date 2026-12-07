package cz.prepis.hovoru

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0B0B0F)) { Screen() }
            }
        }
    }
}

@Composable
fun Screen() {
    val ctx = LocalContext.current
    val activity = ctx as ComponentActivity
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val status by TranscriptStore.status.collectAsState()
    val finalText by TranscriptStore.finalText.collectAsState()
    val interim by TranscriptStore.interim.collectAsState()
    val error by TranscriptStore.error.collectAsState()
    val warning by TranscriptStore.warning.collectAsState()
    val callActive by TranscriptStore.callActive.collectAsState()

    var apiKey by remember { mutableStateOf(Prefs.apiKey(ctx)) }
    var showApiKeyInput by remember { mutableStateOf(apiKey.isBlank()) }
    var keepAwake by remember { mutableStateOf(Prefs.keepAwake(ctx)) }
    var autoStart by remember { mutableStateOf(Prefs.autoStart(ctx)) }
    var hideMyVoice by remember { mutableStateOf(Prefs.hideMyVoice(ctx)) }
    var hasOverlayAccess by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }

    val running = status == TranscriptStore.Status.RUNNING

    fun hasMic() = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasMic()) TranscriptionService.start(ctx)
        else Toast.makeText(ctx, "Bez oprávnění mikrofonu přepis nepůjde", Toast.LENGTH_LONG).show()
    }

    val autoStartPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val hasPhoneState = ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) ==
                PackageManager.PERMISSION_GRANTED
        if (hasMic() && hasPhoneState) {
            autoStart = true
            Prefs.setAutoStart(ctx, true)
        } else {
            autoStart = false
            Prefs.setAutoStart(ctx, false)
            Toast.makeText(
                ctx,
                "Pro automatický přepis povol mikrofon a stav telefonu",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayAccess = Settings.canDrawOverlays(ctx)
    }

    fun setAutoStart(enabled: Boolean) {
        if (!enabled) {
            autoStart = false
            Prefs.setAutoStart(ctx, false)
            return
        }

        val permissions = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_PHONE_STATE
        )
        if (permissions.all {
                ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
            }
        ) {
            autoStart = true
            Prefs.setAutoStart(ctx, true)
        } else {
            autoStartPermLauncher.launch(permissions)
        }
    }

    fun startNow() {
        val need = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

        if (need.isEmpty()) TranscriptionService.start(ctx)
        else permLauncher.launch(need.toTypedArray())
    }

    LaunchedEffect(keepAwake, running) {
        if (keepAwake && running) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(showApiKeyInput) {
        if (!showApiKeyInput) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    val statusText = when (status) {
        TranscriptStore.Status.READY -> "Připraveno"
        TranscriptStore.Status.RUNNING -> "Přepis běží..."
        TranscriptStore.Status.ERROR -> "Chyba připojení"
    }
    val statusColor = when (status) {
        TranscriptStore.Status.READY -> Color(0xFF2E7D32)
        TranscriptStore.Status.RUNNING -> Color(0xFF1565C0)
        TranscriptStore.Status.ERROR -> Color(0xFFC62828)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Stav
        Box(
            Modifier
                .fillMaxWidth()
                .background(statusColor, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            Column {
                Text(statusText, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (callActive) Text("Hovor probíhá", color = Color.White, fontSize = 14.sp)
                if (status == TranscriptStore.Status.ERROR && error.isNotEmpty())
                    Text(error, color = Color.White, fontSize = 14.sp)
            }
        }
        if (warning.isNotEmpty()) {
            Text(warning, color = Color(0xFFFFB74D), fontSize = 14.sp)
        }

        // Nastavení
        if (showApiKeyInput) {
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("DEEPGRAM_API_KEY") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showApiKeyInput) {
                Button(onClick = {
                    val savedApiKey = apiKey.trim()
                    Prefs.setApiKey(ctx, savedApiKey)
                    if (savedApiKey.isNotEmpty()) {
                        apiKey = savedApiKey
                        showApiKeyInput = false
                    }
                    Toast.makeText(ctx, "Klíč uložen", Toast.LENGTH_SHORT).show()
                }) { Text("Uložit klíč") }
            } else {
                OutlinedButton(
                    onClick = { showApiKeyInput = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) { Text("Změnit API klíč", fontSize = 12.sp) }
            }
            OutlinedButton(onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${ctx.packageName}"))
                )
            }) { Text("Mikrofon") }
            OutlinedButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }) { Text("Zpřístupnění") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = keepAwake, onCheckedChange = {
                keepAwake = it; Prefs.setKeepAwake(ctx, it)
            })
            Text("  Nechat displej svítit", color = Color.White)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = autoStart, onCheckedChange = {
                setAutoStart(it)
            })
            Text("  Automaticky při hovoru (vyžaduje službu Zpřístupnění)", color = Color.White, fontSize = 13.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = hideMyVoice, onCheckedChange = {
                hideMyVoice = it
                Prefs.setHideMyVoice(ctx, it)
            })
            Text(
                "  Skrýt můj hlas (přepisovat jen druhou stranu)",
                color = Color.White,
                fontSize = 13.sp
            )
        }
        if (autoStart && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasOverlayAccess) {
            OutlinedButton(
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${ctx.packageName}")
                    )
                    overlaySettingsLauncher.launch(intent)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Povolit automatické zobrazení titulků")
            }
        }

        // Start / stop
        Button(
            onClick = { if (running) TranscriptionService.stop(ctx) else startNow() },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (running) Color(0xFFC62828) else Color(0xFF2E7D32)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            Text(if (running) "Zastavit přepis" else "Spustit přepis", fontSize = 20.sp)
        }

        // Titulky
        val captions = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White)) { append(finalText) }
            if (interim.isNotEmpty()) {
                if (finalText.isNotEmpty()) append("\n")
                withStyle(SpanStyle(color = Color(0xFF9E9E9E))) { append(interim) }
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black, RoundedCornerShape(12.dp))
                .padding(12.dp)
                .verticalScroll(scroll)
        ) {
            Text(
                text = if (captions.isEmpty()) AnnotatedString("Zde se objeví přepis…") else captions,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                color = Color.Gray
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { TranscriptStore.clear() }) { Text("Vymazat text") }
            OutlinedButton(onClick = {
                val all = (finalText + (if (interim.isNotEmpty()) "\n$interim" else "")).trim()
                clipboard.setText(AnnotatedString(all))
                Toast.makeText(ctx, "Zkopírováno", Toast.LENGTH_SHORT).show()
            }) { Text("Kopírovat") }
        }
    }
}
