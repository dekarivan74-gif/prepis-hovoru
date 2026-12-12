package cz.prepis.hovoru

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val speakerColorThemes = listOf(
    listOf(Color(0xFF38BDF8), Color(0xFFFACC15)),
    listOf(Color(0xFFF472B6), Color(0xFF4ADE80)),
    listOf(Color(0xFFFB923C), Color(0xFF60A5FA))
)

internal fun speakerColor(theme: Int, speaker: Int): Color =
    speakerColorThemes[theme.coerceIn(speakerColorThemes.indices)][speaker.coerceIn(0, 1)]

@Composable
fun CaptionSettingsDialog(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    showApiKeyInput: Boolean,
    onShowApiKeyInputChange: (Boolean) -> Unit,
    onSaveApiKey: () -> Unit,
    onOpenMicrophoneSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    captionFontSize: Int,
    onCaptionFontSizeChange: (Int) -> Unit,
    speakerTheme: Int,
    onSpeakerThemeChange: (Int) -> Unit,
    ownSpeaker: Int,
    onOwnSpeakerChange: (Int) -> Unit,
    showOwnSpeech: Boolean,
    onShowOwnSpeechChange: (Boolean) -> Unit,
    contactsPermissionGranted: Boolean,
    onRequestContactsPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fontOptions = listOf(
        18 to R.string.font_size_small,
        24 to R.string.font_size_medium,
        30 to R.string.font_size_large,
        36 to R.string.font_size_extra_large
    )
    val themeOptions = listOf(
        R.string.speaker_theme_sky,
        R.string.speaker_theme_rose,
        R.string.speaker_theme_amber
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(context.getString(R.string.settings)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showApiKeyInput) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = onApiKeyChange,
                        label = { Text(context.getString(R.string.api_key_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = onSaveApiKey,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(context.getString(R.string.save_api_key))
                    }
                } else {
                    OutlinedButton(
                        onClick = { onShowApiKeyInputChange(true) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(context.getString(R.string.change_api_key))
                    }
                }
                OutlinedButton(
                    onClick = onOpenMicrophoneSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(context.getString(R.string.microphone))
                }
                OutlinedButton(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(context.getString(R.string.accessibility))
                }

                Text(context.getString(R.string.caption_font_size))
                fontOptions.chunked(2).forEach { rowOptions ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowOptions.forEach { (size, label) ->
                            OutlinedButton(
                                onClick = { onCaptionFontSizeChange(size) },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (captionFontSize == size) {
                                        Color(0xFF334155)
                                    } else {
                                        Color.Transparent
                                    }
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(context.getString(label))
                            }
                        }
                    }
                }

                Text(context.getString(R.string.preview))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = speakerColor(speakerTheme, 0))) {
                            append(context.getString(R.string.speaker_one))
                            append(' ')
                            append(context.getString(R.string.preview_text))
                        }
                        append("\n")
                        withStyle(SpanStyle(color = speakerColor(speakerTheme, 1))) {
                            append(context.getString(R.string.speaker_two))
                            append(' ')
                            append(context.getString(R.string.preview_text))
                        }
                    },
                    fontSize = captionFontSize.sp,
                    lineHeight = (captionFontSize + 8).sp
                )

                Text(context.getString(R.string.speaker_colors))
                themeOptions.forEachIndexed { index, label ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSpeakerThemeChange(index) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = speakerTheme == index,
                            onClick = { onSpeakerThemeChange(index) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = speakerColor(index, 0)
                            )
                        )
                        Text(
                            context.getString(label),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }

                Text(context.getString(R.string.own_speaker_label))
                (0..1).forEach { speaker ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOwnSpeakerChange(speaker) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = ownSpeaker == speaker,
                            onClick = { onOwnSpeakerChange(speaker) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = speakerColor(speakerTheme, speaker)
                            )
                        )
                        Text(
                            context.getString(
                                if (speaker == 0) R.string.speaker_one else R.string.speaker_two
                            )
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = showOwnSpeech,
                        onCheckedChange = onShowOwnSpeechChange
                    )
                    Text(
                        context.getString(R.string.show_own_speech),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                Text(context.getString(R.string.contacts_permission_explanation))
                if (contactsPermissionGranted) {
                    Text(context.getString(R.string.contacts_permission_granted))
                } else {
                    TextButton(onClick = onRequestContactsPermission) {
                        Text(context.getString(R.string.contacts_permission_button))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(context.getString(R.string.close))
            }
        }
    )
}
