package uk.supersort.returns

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.core.content.FileProvider
import uk.supersort.returns.pdf.ReportPdf
import uk.supersort.returns.ui.FormScreen
import uk.supersort.returns.ui.HomeScreen
import uk.supersort.returns.ui.ScanScreen
import java.io.File

class MainActivity : ComponentActivity() {
    private val vm: ReportViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF1A5FB4))) {
                Surface {
                    BackHandler(enabled = vm.screen != Screen.Home) { vm.back() }
                    when (vm.screen) {
                        Screen.Home -> HomeScreen(vm, onShare = { shareReport() })
                        Screen.Scan -> ScanScreen(vm)
                        Screen.Form -> FormScreen(vm)
                    }
                }
            }
        }
    }

    /** Builds the PDF and opens the Android share sheet (WhatsApp, email, Drive, ...). */
    private fun shareReport() {
        val file = ReportPdf.build(this, vm.parcels.toList(), vm.driverName)
        shareFile(this, file)
    }
}

private fun shareFile(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension.replace('_', ' '))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share returns report"))
}
