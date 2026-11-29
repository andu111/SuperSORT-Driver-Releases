package uk.supersort.returns.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import uk.supersort.returns.ReportViewModel
import uk.supersort.returns.ReturnedParcel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: ReportViewModel, onShare: () -> Unit) {
    var confirmNew by remember { mutableStateOf(false) }
    val today = remember { SimpleDateFormat("EEEE d MMMM yyyy", Locale.UK).format(Date()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text("Returns report"); Text(today, style = MaterialTheme.typography.bodySmall) } },
                actions = {
                    if (vm.signedIn) TextButton(onClick = { vm.logout() }) { Text("Sign out") }
                    if (vm.parcels.isNotEmpty()) {
                        TextButton(onClick = { confirmNew = true }) { Text("New report") }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { vm.startAdding() }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add parcel") })
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Button(
                    onClick = onShare,
                    enabled = vm.parcels.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().height(52.dp),
                ) {
                    Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp))
                    Text("Create PDF & share (${vm.parcels.size})")
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = vm.driverName,
                onValueChange = { vm.driverName = it },
                label = { Text("Driver name (shown on report)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            ShiftCard(vm)
            if (vm.parcels.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No parcels yet.\nTap “Add parcel” to scan the first one.", color = MaterialTheme.colorScheme.outline)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 90.dp)) {
                    items(vm.parcels, key = { it.id }) { p -> ParcelRow(p, onDelete = { vm.remove(p) }) }
                }
            }
        }
    }

    if (confirmNew) AlertDialog(
        onDismissRequest = { confirmNew = false },
        title = { Text("Start a new report?") },
        text = { Text("This clears all ${vm.parcels.size} parcels. Nothing is saved on the device.") },
        confirmButton = { TextButton(onClick = { vm.newReport(); confirmNew = false }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirmNew = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ParcelRow(p: ReturnedParcel, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = p.photoPath?.let { File(it) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.barcode, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(p.reason, style = MaterialTheme.typography.bodyMedium)
                if (p.comment.isNotBlank()) Text(p.comment, style = MaterialTheme.typography.bodySmall, maxLines = 2, color = MaterialTheme.colorScheme.outline)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Remove") }
        }
    }
}

@Composable
private fun ShiftCard(vm: ReportViewModel) {
    if (!vm.signedIn) return
    val s = vm.shift
    val tf = remember { java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.of("Europe/London")) }
    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s?.providerName ?: "Today's shift", style = MaterialTheme.typography.titleSmall)
                if (s != null) {
                    Text(
                        "${tf.format(s.startedAt)} – ${s.endedAt?.let { tf.format(it) } ?: "in progress"} · " +
                            "${s.workedSeconds / 3600}h ${(s.workedSeconds % 3600) / 60}m worked · " +
                            "${s.breakSeconds / 60}m break",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("Included in the PDF with the route map", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                } else {
                    Text(vm.shiftStatus ?: "", style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = { vm.loadShift() }) { Text("Refresh") }
        }
    }
}
