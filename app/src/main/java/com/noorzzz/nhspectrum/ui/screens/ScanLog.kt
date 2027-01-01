package com.noorzzz.nhspectrum.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noorzzz.nhspectrum.data.models.*
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ScanLogButton(vm: ScannerViewModel) {
    TextButton(onClick = { vm.scanLogOpen.value = true }) { Text("Scan log") }
}

// The host stays composed while Android's document picker covers Settings or Map.
@Composable
internal fun ScanLogDialog(vm: ScannerViewModel) {
    val open by vm.scanLogOpen.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val csv = pending
        pending = null
        if (uri != null && csv != null) scope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(csv) }
                }
                "CSV saved"
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) { "Could not save CSV" }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    if (!open) return
    if (confirm) {
        AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Clear scan log?") },
            text = { Text("Pauses phone scans and clears readings, counts, channel history, waterfall and console. Saved routes and exported files stay. A connected ESP32 may send new events.") },
            confirmButton = { TextButton(onClick = {
                vm.clearReadings()
                pending = null
                confirm = false
                vm.scanLogOpen.value = false
            }) { Text("Pause and clear", color = ThreatColor) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
        return
    }
    val logged by vm.logged.collectAsStateWithLifecycle()
    val recording by vm.wardriveState.collectAsStateWithLifecycle()
    val live by vm.snapshot.collectAsStateWithLifecycle()
    val seen by vm.seen.collectAsStateWithLifecycle()
    var group by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val labels = remember { LogLabels() }
    val lines = remember(live,group,labels) { live.logLines(group,labels) }
    val lastPage = ((lines.size-1)/8).coerceAtLeast(0)
    val current = page.coerceAtMost(lastPage)
    val counts = listOf(live.wifi.size, live.ble.size, live.cell.count { !it.signalOnly }, live.drones.size)
    AlertDialog(onDismissRequest = { vm.scanLogOpen.value = false }, title = { Text("Scan log") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row {
                Text("Source", Modifier.weight(2f))
                Text("Now", Modifier.weight(1f))
                Text("Seen", Modifier.weight(1f))
                Text("Log", Modifier.weight(1f))
            }
            HorizontalDivider()
            listOf("Wi-Fi","BLE","Cells","RID hints").forEachIndexed { index, label ->
                Row {
                    Text(label, Modifier.weight(2f))
                    Text(counts[index].toString(), Modifier.weight(1f))
                    Text(seen[index].toString(), Modifier.weight(1f))
                    Text(logged[index].toString(), Modifier.weight(1f), color = Accent)
                }
            }
            Text("Seen counts IDs once per session. Log adds sessions until cleared. A new session or a changed ID can count the same device again. + means the limit was reached.", fontSize = 13.sp)
            Text("Cells include neighbors. RID hints are part of BLE.", fontSize = 13.sp)
            HorizontalDivider()
            Text("Current readings", color = Accent)
            Choices(listOf("Wi-Fi","BLE","Cell","RID"), group) { group = it; page = 0 }
            Text("IDs are private labels for this view. Only Wi-Fi reports network security. Pairing describes this phone.", fontSize = 12.sp, color = TextDim)
            if (lines.isEmpty()) Text("No current readings", fontSize = 13.sp)
            else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Local ID", color = TextDim, fontSize = 12.sp)
                    Text(if (group == 0) "Security" else "Status", color = TextDim, fontSize = 12.sp)
                }
                lines.drop(current*8).take(8).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(row.label, fontSize = 13.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                        Text(row.security, fontSize = 13.sp)
                    }
                }
                if (lastPage > 0) Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TextButton(enabled = current > 0, onClick = { page = current-1 }) { Text("Back") }
                    Text("${current+1} / ${lastPage+1}")
                    TextButton(enabled = current < lastPage, onClick = { page = current+1 }) { Text("Next") }
                }
            }
            HorizontalDivider()
            Text("Summary groups current readings by security or role with peak signal. Both CSVs omit IDs and location.", fontSize = 12.sp, color = TextDim)
            OutlinedButton(onClick = {
                pending = live.summaryCsv()
                try { save.launch("NHSpectrum-summary.csv") }
                catch (_: RuntimeException) {
                    pending = null
                    Toast.makeText(context, "File picker unavailable", Toast.LENGTH_SHORT).show()
                }
            }, enabled = pending == null && !recording.isRecording && counts.any { it > 0 },
                modifier = Modifier.fillMaxWidth()) { Text("Export summary CSV") }
            if (recording.isRecording) Text("Stop route recording to export counts.", color = WarningColor, fontSize = 13.sp)
            OutlinedButton(onClick = {
                // The system picker backgrounds the app and can empty the live list.
                pending = countsCsv(live,seen,logged)
                try { save.launch("NHSpectrum-counts.csv") }
                catch (_: RuntimeException) {
                    pending = null
                    Toast.makeText(context, "File picker unavailable", Toast.LENGTH_SHORT).show()
                }
            }, enabled = pending == null && !recording.isRecording, modifier = Modifier.fillMaxWidth()) { Text("Export counts CSV") }
        } },
        confirmButton = { TextButton(onClick = { vm.scanLogOpen.value = false }) { Text("Done") } },
        dismissButton = { TextButton(onClick = { confirm = true }) { Text("Clear scan log", color = ThreatColor) } })
}
