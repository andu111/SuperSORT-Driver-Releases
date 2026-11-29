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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.supersort.returns.selfed.RouteMap
import uk.supersort.returns.ui.LoginScreen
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
                    BackHandler(enabled = vm.screen == Screen.Scan || vm.screen == Screen.Form) { vm.back() }
                    when (vm.screen) {
                        Screen.Login -> LoginScreen(vm)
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
        val parcels = vm.parcels.toList()
        val shift = vm.shift
        val driver = vm.driverName
        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) {
                val map = shift?.let { RouteMap.render(it.route) }
                ReportPdf.build(this@MainActivity, parcels, driver, shift, map)
            }
            shareFile(this@MainActivity, file)
        }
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
