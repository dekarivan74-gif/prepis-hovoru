package cz.prepis.hovoru

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.provider.ContactsContract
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
    val finalSegments by TranscriptStore.finalSegments.collectAsState()
    val interim by TranscriptStore.interim.collectAsState()
    val interimSpeaker by TranscriptStore.interimSpeaker.collectAsState()
    val error by TranscriptStore.error.collectAsState()
    val warning by TranscriptStore.warning.collectAsState()
    val callActive by TranscriptStore.callActive.collectAsState()

    var apiKey by remember { mutableStateOf(Prefs.apiKey(ctx)) }
    var showApiKeyInput by remember { mutableStateOf(apiKey.isBlank()) }
    var keepAwake by remember { mutableStateOf(Prefs.keepAwake(ctx)) }
    var autoStart by remember { mutableStateOf(Prefs.autoStart(ctx)) }
    var captionFontSize by remember { mutableStateOf(Prefs.captionFontSize(ctx)) }
    var speakerTheme by remember { mutableStateOf(Prefs.speakerTheme(ctx)) }
    var ownSpeaker by remember { mutableStateOf(Prefs.ownSpeaker(ctx)) }
    var showOwnSpeech by remember { mutableStateOf(Prefs.showOwnSpeech(ctx)) }
    var showSettings by remember { mutableStateOf(false) }
    var contactsPermissionGranted by remember {
        mutableStateOf(
            ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val running = status == TranscriptStore.Status.RUNNING

    fun hasMic() = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun lookupContactName(context: Context, phoneNumber: String): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) return null

        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        return try {
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
        } catch (_: SecurityException) {
            Toast.makeText(
                context,
                R.string.contacts_lookup_unavailable,
                Toast.LENGTH_LONG
            ).show()
            null
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasMic()) TranscriptionService.start(ctx)
        else Toast.makeText(
            ctx,
            ctx.getString(R.string.permission_mic_denied),
            Toast.LENGTH_LONG
        ).show()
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
                ctx.getString(R.string.autostart_permissions_required),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        contactsPermissionGranted = granted
        Toast.makeText(
            ctx,
            if (granted) R.string.contacts_permission_granted
            else R.string.contacts_permission_denied,
            Toast.LENGTH_LONG
        ).show()
    }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val contactUri = result.data?.data
            if (contactUri == null) {
                Toast.makeText(ctx, R.string.contact_not_found, Toast.LENGTH_LONG).show()
            } else {
                val columns = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                val pickedContact = try {
                    ctx.contentResolver.query(contactUri, columns, null, null, null)?.use {
                        if (!it.moveToFirst()) {
                            null
                        } else {
                            val nameIndex = it.getColumnIndex(
                                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                            )
                            val numberIndex = it.getColumnIndex(
                                ContactsContract.CommonDataKinds.Phone.NUMBER
                            )
                            val name =
                                if (nameIndex >= 0) it.getString(nameIndex).orEmpty() else ""
                            val number =
                                if (numberIndex >= 0) it.getString(numberIndex).orEmpty() else ""
                            name to number
                        }
                    }
                } catch (_: SecurityException) {
                    Toast.makeText(ctx, R.string.contact_not_found, Toast.LENGTH_LONG).show()
                    null
                }
                if (pickedContact == null) {
                    Toast.makeText(ctx, R.string.contact_not_found, Toast.LENGTH_LONG).show()
                } else {
                    val number = pickedContact.second.trim()
                    if (number.isEmpty()) {
                        Toast.makeText(
                            ctx,
                            R.string.contact_phone_missing,
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val pickerName = pickedContact.first.trim()
                        val contactName = if (contactsPermissionGranted) {
                            lookupContactName(ctx, number) ?: pickerName
                        } else {
                            pickerName
                        }
                        try {
                            ctx.startActivity(
                                Intent(
                                    Intent.ACTION_DIAL,
                                    Uri.fromParts("tel", number, null)
                                )
                            )
                            contactName.takeIf { it.isNotBlank() }?.let { name ->
                                Toast.makeText(
                                    ctx,
                                    ctx.getString(R.string.dialing_contact, name),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(
                                ctx,
                                R.string.dialer_unavailable,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        }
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

    fun hangUp() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Toast.makeText(ctx, R.string.end_call_unavailable, Toast.LENGTH_SHORT).show()
            return
        }

        if (ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(ctx, R.string.end_call_permission_denied, Toast.LENGTH_SHORT).show()
            return
        }

        val telecomManager = ctx.getSystemService(TelecomManager::class.java)
        if (telecomManager == null) {
            Toast.makeText(ctx, R.string.end_call_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            if (!telecomManager.endCall()) {
                Toast.makeText(ctx, R.string.no_call_to_end, Toast.LENGTH_SHORT).show()
            }
        } catch (_: SecurityException) {
            Toast.makeText(ctx, R.string.end_call_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    val endCallPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) hangUp()
        else Toast.makeText(ctx, R.string.end_call_permission_denied, Toast.LENGTH_SHORT).show()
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
        TranscriptStore.Status.READY -> ctx.getString(R.string.status_ready)
        TranscriptStore.Status.RUNNING -> ctx.getString(R.string.status_running)
        TranscriptStore.Status.ERROR -> ctx.getString(R.string.status_error)
    }
    val statusColor = when (status) {
        TranscriptStore.Status.READY -> Color(0xFF81C784)
        TranscriptStore.Status.RUNNING -> Color(0xFF1565C0)
        TranscriptStore.Status.ERROR -> Color(0xFFC62828)
    }
    val statusTextColor = if (status == TranscriptStore.Status.READY) {
        Color(0xFF111827)
    } else {
        Color.White
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                ctx.getString(R.string.app_name),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    contactPickerLauncher.launch(
                        Intent(Intent.ACTION_PICK)
                            .setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)
                    )
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(ctx.getString(R.string.contacts), fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = {
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_DIAL))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(ctx, R.string.dialer_unavailable, Toast.LENGTH_LONG).show()
                    }
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(ctx.getString(R.string.dialer), fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { showSettings = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("⚙️ ${ctx.getString(R.string.settings)}", fontSize = 12.sp)
            }
        }

        if (showSettings) {
            CaptionSettingsDialog(
                captionFontSize = captionFontSize,
                onCaptionFontSizeChange = {
                    captionFontSize = it
                    Prefs.setCaptionFontSize(ctx, it)
                },
                speakerTheme = speakerTheme,
                onSpeakerThemeChange = {
                    speakerTheme = it
                    Prefs.setSpeakerTheme(ctx, it)
                },
                ownSpeaker = ownSpeaker,
                onOwnSpeakerChange = {
                    ownSpeaker = it
                    Prefs.setOwnSpeaker(ctx, it)
                },
                showOwnSpeech = showOwnSpeech,
                onShowOwnSpeechChange = {
                    showOwnSpeech = it
                    Prefs.setShowOwnSpeech(ctx, it)
                },
                contactsPermissionGranted = contactsPermissionGranted,
                onRequestContactsPermission = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                onDismiss = { showSettings = false }
            )
        }

        // Stav
        Box(
            Modifier
                .fillMaxWidth()
                .background(statusColor, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            Column {
                Text(statusText, color = statusTextColor, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (callActive) Text(
                    ctx.getString(R.string.call_in_progress),
                    color = statusTextColor,
                    fontSize = 14.sp
                )
                if (status == TranscriptStore.Status.ERROR && error.isNotEmpty())
                    Text(error, color = statusTextColor, fontSize = 14.sp)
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
                label = { Text(ctx.getString(R.string.api_key_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showApiKeyInput) {
                Button(onClick = {
                    val savedApiKey = apiKey.trim()
                    if (savedApiKey.isEmpty()) {
                        Toast.makeText(ctx, R.string.api_key_empty, Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    Prefs.setApiKey(ctx, savedApiKey)
                    apiKey = savedApiKey
                    showApiKeyInput = false
                    Toast.makeText(ctx, R.string.api_key_saved, Toast.LENGTH_SHORT).show()
                }) { Text(ctx.getString(R.string.save_api_key)) }
            } else {
                OutlinedButton(
                    onClick = { showApiKeyInput = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) { Text(ctx.getString(R.string.change_api_key), fontSize = 12.sp) }
            }
            OutlinedButton(onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${ctx.packageName}"))
                )
            }) { Text(ctx.getString(R.string.microphone)) }
            OutlinedButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }) { Text(ctx.getString(R.string.accessibility)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = keepAwake, onCheckedChange = {
                keepAwake = it; Prefs.setKeepAwake(ctx, it)
            })
            Text(ctx.getString(R.string.keep_screen_on), color = Color.White)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = autoStart, onCheckedChange = {
                setAutoStart(it)
            })
            Text(
                ctx.getString(R.string.auto_start_call),
                color = Color.White,
                fontSize = 13.sp
            )
        }
        // Start / stop
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { if (running) TranscriptionService.stop(ctx) else startNow() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) Color(0xFFC62828) else Color(0xFF2E7D32)
                ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    ctx.getString(
                        if (running) R.string.stop_transcription else R.string.start_transcription
                    ),
                    fontSize = 16.sp
                )
            }
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                        ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        endCallPermissionLauncher.launch(Manifest.permission.ANSWER_PHONE_CALLS)
                    } else {
                        hangUp()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(ctx.getString(R.string.end_call), fontSize = 16.sp)
            }
        }

        // Titulky
        val visibleFinalSegments = finalSegments.filter {
            showOwnSpeech || it.speaker != ownSpeaker
        }
        val visibleInterim = interim.takeIf {
            showOwnSpeech || interimSpeaker != ownSpeaker
        }.orEmpty()
        val captions = buildAnnotatedString {
            visibleFinalSegments.forEachIndexed { index, segment ->
                if (index > 0) append("\n")
                val speakerColor = speakerColor(speakerTheme, segment.speaker)
                withStyle(SpanStyle(color = speakerColor)) {
                    when (segment.speaker) {
                        0 -> withStyle(
                            SpanStyle(
                                color = speakerColor.copy(alpha = 0.75f),
                                fontSize = (captionFontSize - 8).coerceAtLeast(12).sp,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(ctx.getString(R.string.speaker_one))
                            append(' ')
                        }
                        1 -> withStyle(
                            SpanStyle(
                                color = speakerColor.copy(alpha = 0.75f),
                                fontSize = (captionFontSize - 8).coerceAtLeast(12).sp,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(ctx.getString(R.string.speaker_two))
                            append(' ')
                        }
                    }
                    append(segment.text)
                }
            }
            if (visibleInterim.isNotEmpty()) {
                if (visibleFinalSegments.isNotEmpty()) append("\n")
                withStyle(
                    SpanStyle(
                        color = speakerColor(speakerTheme, interimSpeaker),
                        fontSize = captionFontSize.sp
                    )
                ) { append(visibleInterim) }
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
                text = if (captions.isEmpty()) {
                    AnnotatedString(ctx.getString(R.string.transcript_placeholder))
                } else {
                    captions
                },
                fontSize = captionFontSize.sp,
                lineHeight = (captionFontSize + 8).sp,
                color = Color.Gray
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { TranscriptStore.clear() }) {
                Text(ctx.getString(R.string.clear_text))
            }
            OutlinedButton(onClick = {
                val all = (TranscriptStore.fullPlainText() +
                    (if (interim.isNotEmpty()) "\n$interim" else "")).trim()
                clipboard.setText(AnnotatedString(all))
                Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
            }) { Text(ctx.getString(R.string.copy)) }
        }
    }
}
