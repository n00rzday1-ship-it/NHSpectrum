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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.noorzzz.nhspectrum.ui.theme.*

private data class LanguageOption(val tag: String, val label: String)

@OptIn(ExperimentalLayoutApi::class)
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
    var language by remember { mutableStateOf(prefs.getString("language", "en") ?: "en") }
    var accentName by remember { mutableStateOf(accents.entries.firstOrNull { it.value == Accent }?.key ?: "Teal") }
    var languageMenu by remember { mutableStateOf(false) }
    var showDisclaimer by remember { mutableStateOf(false) }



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
            Choice(stringResource(R.string.saver), config.economy) { vm.configure(config.copy(economy = it)) }
        }
        SettingsSection(stringResource(R.string.settings_locator)) {
            Choice(stringResource(R.string.paired_audio), config.pairedAudio) { vm.configure(config.copy(pairedAudio = it)) }
            Text(stringResource(R.string.locator_note), color = TextDim, fontSize = 13.sp)
            if (config.pairedAudio) TestBeep()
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
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                accents.forEach { (name, tint) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.clickable {
                            accentName = name
                            setAccentColor(tint)
                            prefs.edit().putString("accent_name", name).apply()
                        }.padding(3.dp)) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(tint)
                            .border(if (accentName == name) 3.dp else 1.dp,
                                if (accentName == name) TextPrimary else Border, CircleShape))
                        Text(name, color = if (accentName == name) TextPrimary else TextMuted, fontSize = 11.sp)
                    }
                }
            }
        }

        SettingsSection(stringResource(R.string.interface_font)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                typefaces.forEach { (name, typeface) ->
                    androidx.compose.material3.FilterChip(selected = typefaceName == name,
                        onClick = {
                            selectFont(name)
                            prefs.edit().putString("font_name", name).apply()
                        }, label = { Text(name, fontFamily = typeface) })
                }
            }
            Text("NH Spectrum    0123456789   /   dBm", color = Accent, fontSize = 14.sp)
            Choice(stringResource(R.string.show_intro), config.showIntro) { vm.configure(config.copy(showIntro = it)) }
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

        Column(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NHSpectrum V.${com.noorzzz.nhspectrum.BuildConfig.VERSION_NAME}", color = Accent,
                fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("Created by Noorzzz", color = TextDim, fontSize = 12.sp)
        }
    }

    if (showDisclaimer) {
        AlertDialog(
            onDismissRequest = { showDisclaimer = false },
            containerColor = Panel,
            title = { Text(stringResource(R.string.settings_disclaimer_title), color = Accent, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(R.string.settings_disclaimer_text), modifier = Modifier.verticalScroll(rememberScrollState()),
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
