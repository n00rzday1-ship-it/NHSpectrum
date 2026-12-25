package com.noorzzz.nhspectrum.ui.screens

import com.noorzzz.nhspectrum.R

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.noorzzz.nhspectrum.ui.theme.*

private data class LanguageOption(val tag: String, val label: String)
private data class AccentOption(val name: String, val color: Color)

@Composable
fun SettingsScreen(vm: ScannerViewModel) {
    val config by vm.settings.collectAsState()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nhspectrum_prefs", 0) }
    val scope = rememberCoroutineScope()
    val crashLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val report = withContext(Dispatchers.IO) {
                runCatching { File(context.filesDir, "nhspectrum-last-crash.txt").readText() }.getOrNull()
            }
            val saved = report != null && withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(report) }
                        ?: error("Cannot open destination")
                }.isSuccess
            }
            Toast.makeText(context, if (saved) context.getString(R.string.report_saved) else context.getString(R.string.report_error), Toast.LENGTH_LONG).show()
        }
    }
    val languages = remember {
        listOf(
            LanguageOption("en", "English"),
            LanguageOption("es", "Español"),
            LanguageOption("hi", "हिन्दी"),
            LanguageOption("ml", "മലയാളം"),
            LanguageOption("ar", "العربية"),
            LanguageOption("fr", "Français"),
            LanguageOption("de", "Deutsch"),
            LanguageOption("pt", "Português")
        )
    }
    val accents = remember {
        listOf(
            AccentOption("Teal", Color(0xFF20D6B2)),
            AccentOption("Cyber Blue", Color(0xFF35A7FF)),
            AccentOption("Violet", Color(0xFFB28BFF)),
            AccentOption("Amber", Color(0xFFFFB454)),
            AccentOption("Crimson", Color(0xFFFF667A)),
            AccentOption("Lime", Color(0xFF9BD95A))
        )
    }
    var language by remember { mutableStateOf(prefs.getString("language", "en") ?: "en") }
    var accentName by remember { mutableStateOf(prefs.getString("accent_name", "Teal") ?: "Teal") }
    var languageMenu by remember { mutableStateOf(false) }
    var showDisclaimer by remember { mutableStateOf(false) }



    LaunchedEffect(Unit) {
        accents.firstOrNull { it.name == accentName }?.let { setAccentColor(it.color) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.settings_title), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(stringResource(R.string.settings_intro), color = TextMuted, fontSize = 14.sp)

        SettingsSection(stringResource(R.string.scan_sources)) {
            Text(stringResource(R.string.sources_note), color = TextDim, fontSize = 13.sp)
            Choice("Wi-Fi", config.wifi) { vm.configure(config.copy(wifi = it)) }
            Choice("Bluetooth", config.bluetooth) { vm.configure(config.copy(bluetooth = it)) }
            Choice(stringResource(R.string.cellular), config.cellular) { vm.configure(config.copy(cellular = it)) }
            Choice(stringResource(R.string.auto_scan), config.autoScan) { vm.configure(config.copy(autoScan = it)) }
            Choice(stringResource(R.string.paired_audio), config.pairedAudio) { vm.configure(config.copy(pairedAudio = it)) }
            Choice(stringResource(R.string.saver), config.economy) { vm.configure(config.copy(economy = it)) }
        }
        SettingsSection(stringResource(R.string.display_group)) {
            Choice(stringResource(R.string.cached), config.offlineMap) { vm.configure(config.copy(offlineMap = it)) }
            Choice(stringResource(R.string.samples), config.showDensity) { vm.configure(config.copy(showDensity = it)) }
            Choice(stringResource(R.string.show_intro), config.showIntro) { vm.configure(config.copy(showIntro = it)) }
            Choice(stringResource(R.string.reduce_motion), config.quietDisplay) { vm.configure(config.copy(quietDisplay = it)) }
            Text(stringResource(R.string.tiles_note), fontSize = 13.sp, color = TextDim)
        }
        SettingsSection(stringResource(R.string.settings_language)) {
            Box {
                SettingsRow(stringResource(R.string.settings_app_language), languages.firstOrNull { it.tag == language }?.label ?: "English",
                    Modifier.clickable { languageMenu = true })
                DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                    languages.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                language = option.tag
                                prefs.edit().putString("language", option.tag).apply()
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(option.tag))
                                languageMenu = false
                            }
                        )
                    }
                }
            }
            Text(stringResource(R.string.settings_language_help), color = TextMuted, fontSize = 13.sp)
        }

        SettingsSection(stringResource(R.string.settings_accent)) {
            Text(stringResource(R.string.settings_accent_desc), color = TextMuted, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                accents.forEach { option ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.clickable {
                            accentName = option.name
                            setAccentColor(option.color)
                            prefs.edit().putString("accent_name", option.name).apply()
                        }.padding(3.dp)) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(option.color)
                            .border(if (accentName == option.name) 3.dp else 1.dp,
                                if (accentName == option.name) TextPrimary else Border, CircleShape))
                        Text(option.name, color = if (accentName == option.name) TextPrimary else TextMuted, fontSize = 11.sp)
                    }
                }
            }
        }

        SettingsSection(stringResource(R.string.settings_privacy)) {
            TextButton(onClick = {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + context.packageName)))
            }) { Text(stringResource(R.string.permissions)) }
            TextButton(onClick = { vm.clearReadings()
                Toast.makeText(context, "Scans paused and memory cleared", Toast.LENGTH_SHORT).show()
            }) { Text(stringResource(R.string.clear_readings)) }
            Text(stringResource(R.string.clear_note), color = TextDim, fontSize = 13.sp)
            SettingsRow(stringResource(R.string.settings_disclaimer), stringResource(R.string.settings_view), Modifier.clickable { showDisclaimer = true })
            Text(stringResource(R.string.settings_privacy_help), color = TextMuted, fontSize = 13.sp)
        }

        SettingsSection(stringResource(R.string.diagnostics)) {
            SettingsRow(stringResource(R.string.export_report), "TXT", Modifier.clickable {
                val report = File(context.filesDir, "nhspectrum-last-crash.txt")
                if (report.exists()) crashLogLauncher.launch("NHSpectrum-crash-log.txt")
                else Toast.makeText(context, context.getString(R.string.no_report), Toast.LENGTH_SHORT).show()
            })
            Text(stringResource(R.string.report_note), color = TextMuted, fontSize = 13.sp)
        }

        Text("NHSpectrum ${com.noorzzz.nhspectrum.BuildConfig.VERSION_NAME} · created by Noorzzz/Hiddie",
            color = TextDim, fontSize = 12.sp)
        Text(stringResource(R.string.settings_footer), color = TextMuted, fontSize = 9.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp))
    }

    if (showDisclaimer) {
        AlertDialog(
            onDismissRequest = { showDisclaimer = false },
            containerColor = Panel,
            title = { Text(stringResource(R.string.settings_disclaimer_title), color = Accent, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(R.string.settings_disclaimer_text),
                    color = TextDim, fontSize = 14.sp
                )
            },
            confirmButton = { TextButton(onClick = { showDisclaimer = false }) { Text(stringResource(R.string.settings_disclaimer_confirm), color = Accent) } }
        )
    }

}

@Composable
private fun SettingsSection(title: String, sectionContent: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(Panel, RoundedCornerShape(10.dp))
            .border(1.dp, Border, RoundedCornerShape(10.dp))
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = {
            Text(title, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
            sectionContent(this)
        }
    )
}

@Composable
private fun SettingsRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(Modifier.fillMaxWidth().then(modifier), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Choice(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextPrimary, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = value, onCheckedChange = null)
    }
}
