package uk.supersort.returns

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import java.io.File

enum class Screen { Home, Scan, Form }

/**
 * Holds today's report in memory only. Nothing is persisted: closing the app
 * (or the system killing it) discards the report. Photos live in the cache dir.
 */
class ReportViewModel(app: Application) : AndroidViewModel(app) {

    val parcels = mutableStateListOf<ReturnedParcel>()
    var driverName by mutableStateOf("")
    var screen by mutableStateOf(Screen.Home)
        private set

    // Draft of the parcel being added
    var draftBarcode by mutableStateOf("")
    var draftFormat by mutableStateOf("")
    var draftPhotoPath by mutableStateOf<String?>(null)
    var draftReason by mutableStateOf<String?>(null)
    var draftComment by mutableStateOf("")

    /** Set when the barcode scanned is already in today's report. */
    val isDuplicate: Boolean
        get() = parcels.any { it.barcode == draftBarcode }

    val canSave: Boolean
        get() = draftBarcode.isNotBlank() && draftPhotoPath != null && draftReason != null

    private val photoDir get() = File(getApplication<Application>().cacheDir, "photos").apply { mkdirs() }

    fun newPhotoFile(): File = File(photoDir, "p_${System.currentTimeMillis()}.jpg")

    fun startAdding() {
        clearDraft()
        screen = Screen.Scan
    }

    fun onScanned(value: String, format: String) {
        draftBarcode = value
        draftFormat = format
        screen = Screen.Form
    }

    /** Lets the driver type the code if the label is unreadable. */
    fun enterManually() {
        draftFormat = "Manual"
        screen = Screen.Form
    }

    fun save() {
        if (!canSave) return
        parcels.add(
            ReturnedParcel(
                barcode = draftBarcode,
                format = draftFormat,
                photoPath = draftPhotoPath,
                reason = draftReason!!,
                comment = draftComment.trim(),
            )
        )
        draftPhotoPath = null // now owned by the parcel
        clearDraft()
        screen = Screen.Home
    }

    fun cancelAdding() {
        clearDraft()
        screen = Screen.Home
    }

    fun remove(parcel: ReturnedParcel) {
        parcels.remove(parcel)
        parcel.photoPath?.let { File(it).delete() }
    }

    fun newReport() {
        parcels.toList().forEach { remove(it) }
        File(getApplication<Application>().cacheDir, "reports").deleteRecursively()
    }

    fun back(): Boolean = when (screen) {
        Screen.Home -> false
        else -> { cancelAdding(); true }
    }

    private fun clearDraft() {
        draftPhotoPath?.let { File(it).delete() }
        draftBarcode = ""
        draftFormat = ""
        draftPhotoPath = null
        draftReason = null
        draftComment = ""
    }
}
