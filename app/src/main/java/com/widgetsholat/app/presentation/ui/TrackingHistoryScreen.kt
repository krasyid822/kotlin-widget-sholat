package com.widgetsholat.app.presentation.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.widgetsholat.app.domain.model.PrayerTrackingSession
import com.widgetsholat.app.domain.repository.TrackingRepository
import com.widgetsholat.app.domain.util.TrackingChartAggregator
import com.widgetsholat.app.domain.util.TrackingJsonCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.koinInject

@Composable
fun TrackingHistoryScreen(
    modifier: Modifier = Modifier,
    trackingRepository: TrackingRepository = koinInject()
) {
    val sessions by trackingRepository.observeAllCompleted()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingImportSessions by remember { mutableStateOf<List<PrayerTrackingSession>?>(null) }

    val today = Instant.fromEpochMilliseconds(System.currentTimeMillis())
        .toLocalDateTime(TimeZone.currentSystemDefault()).date

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val allSessions = withContext(Dispatchers.IO) {
                    trackingRepository.getAllSessions()
                }
                val now = Instant.fromEpochMilliseconds(System.currentTimeMillis())
                val json = TrackingJsonCodec.encode(allSessions, now)
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: error("Gagal membuka file tujuan untuk menulis.")
                    output.bufferedWriter(Charsets.UTF_8).use { writer ->
                        writer.write(json)
                    }
                }
                allSessions.size
            }
            result.onSuccess { count ->
                snackbarHostState.showSnackbar("Berhasil mengekspor $count data tracking.")
            }.onFailure { err ->
                snackbarHostState.showSnackbar(
                    "Gagal mengekspor: ${err.message ?: "kesalahan tidak diketahui"}"
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val content = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Gagal membuka file JSON.")
                    input.bufferedReader(Charsets.UTF_8).use { reader ->
                        reader.readText()
                    }
                }
                val parsed = TrackingJsonCodec.decode(content)
                val hasExisting = withContext(Dispatchers.IO) {
                    trackingRepository.hasAnySessions()
                }
                parsed to hasExisting
            }
            result.onSuccess { (parsed, hasExisting) ->
                if (hasExisting) {
                    pendingImportSessions = parsed
                } else {
                    withContext(Dispatchers.IO) {
                        trackingRepository.replaceAllSessions(parsed)
                    }
                    snackbarHostState.showSnackbar("Berhasil mengimpor ${parsed.size} data tracking.")
                }
            }.onFailure { err ->
                snackbarHostState.showSnackbar(
                    "Gagal mengimpor: ${err.message ?: "format JSON tidak valid"}"
                )
            }
        }
    }

    pendingImportSessions?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingImportSessions = null },
            title = { Text("Timpa Data Tracking?") },
            text = {
                Text(
                    "Sudah ada data tracking yang tersimpan. Mengimpor ${pending.size} data dari file JSON akan menghapus dan menimpa seluruh data yang ada saat ini. Lanjutkan?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportSessions = null
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    trackingRepository.replaceAllSessions(pending)
                                }
                            }.onSuccess {
                                snackbarHostState.showSnackbar(
                                    "Berhasil mengimpor ${pending.size} data tracking."
                                )
                            }.onFailure { err ->
                                snackbarHostState.showSnackbar(
                                    "Gagal mengimpor: ${err.message ?: "kesalahan tidak diketahui"}"
                                )
                            }
                        }
                    }
                ) {
                    Text("Timpa Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportSessions = null }) {
                    Text("Batal")
                }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tabel Tracking Sholat",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                    ) {
                        Text("Impor")
                    }
                    FilledTonalButton(
                        onClick = {
                            exportLauncher.launch("tracking-sholat-$today.json")
                        }
                    ) {
                        Text("Ekspor")
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            if (sessions.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Belum ada riwayat tracking sholat yang selesai.",
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                val chartSummary = remember(sessions, today) {
                    TrackingChartAggregator.aggregate(sessions = sessions, today = today)
                }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item(key = "tracking_charts") {
                        TrackingChartsSection(summary = chartSummary)
                    }
                    items(sessions, key = { it.id }) { session ->
                        TrackingSessionCard(session)
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun TrackingSessionCard(session: PrayerTrackingSession) {
    val tz = TimeZone.currentSystemDefault()
    val p0Str = session.p0Timestamp?.let {
        val local = it.toLocalDateTime(tz)
        "%02d:%02d".format(local.hour, local.minute)
    } ?: "-"

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${session.date} • ${session.prayerName.displayName}",
                    fontWeight = FontWeight.Bold
                )
                session.category?.let { cat ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "P0: $p0Str • P1: ${session.p1Mode?.label ?: "-"} • P2: ${session.p2Location?.label ?: "-"}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
