package uk.supersort.returns.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import uk.supersort.returns.ReportViewModel
import uk.supersort.returns.ReturnReasons
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormScreen(vm: ReportViewModel) {
    val context = LocalContext.current
    var pendingFile by remember { mutableStateOf<File?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingFile
        if (ok && f != null) {
            vm.draftPhotoPath?.let { File(it).delete() }
            vm.draftPhotoPath = f.absolutePath
        } else f?.delete()
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Parcel details") }) },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Row(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { vm.cancelAdding() }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                    Button(onClick = { vm.save() }, enabled = vm.canSave, modifier = Modifier.weight(2f).height(52.dp)) { Text("Add to report") }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedTextField(
                value = vm.draftBarcode,
                onValueChange = { vm.draftBarcode = it.trim() },
                label = { Text("Barcode (${vm.draftFormat})") },
                singleLine = true,
                isError = vm.isDuplicate,
                supportingText = { if (vm.isDuplicate) Text("Already in today's report") },
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Photo", style = MaterialTheme.typography.titleSmall)
            Box(
                Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val path = vm.draftPhotoPath
                if (path != null) AsyncImage(File(path), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxSize()) {}
            }
            OutlinedButton(onClick = {
                val f = vm.newPhotoFile().also { pendingFile = it }
                takePhoto.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f))
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.PhotoCamera, null); Spacer(Modifier.width(8.dp))
                Text(if (vm.draftPhotoPath == null) "Take photo" else "Retake photo")
            }

            Text("Reason for return", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReturnReasons.forEach { r ->
                    FilterChip(selected = vm.draftReason == r, onClick = { vm.draftReason = r }, label = { Text(r) })
                }
            }

            OutlinedTextField(
                value = vm.draftComment,
                onValueChange = { vm.draftComment = it },
                label = { Text("Comments (optional)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
