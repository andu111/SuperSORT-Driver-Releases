package uk.supersort.returns

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import uk.supersort.returns.selfed.ApiException
import uk.supersort.returns.selfed.SelfedApi
import uk.supersort.returns.selfed.SelfedSession
import uk.supersort.returns.selfed.SelfedShift
import java.io.File

enum class Screen { Login, Home, Scan, Form }

/**
 * Holds today's report in memory only. Nothing is persisted: closing the app
 * (or the system killing it) discards the report. Photos live in the cache dir.
 */
class ReportViewModel(app: Application) : AndroidViewModel(app) {

    val parcels = mutableStateListOf<ReturnedParcel>()
    var driverName by mutableStateOf("")
    var screen by mutableStateOf(Screen.Login)
        private set

    // SelfED login + today's Amazon DSP shift (memory only)
    private var session: SelfedSession? = null
    var loginBusy by mutableStateOf(false); private set
    var loginError by mutableStateOf<String?>(null); private set
    var shift by mutableStateOf<SelfedShift?>(null); private set
    var shiftStatus by mutableStateOf<String?>(null); private set
    val signedIn: Boolean get() = session != null

    fun login(username: String, password: String) {
        loginBusy = true; loginError = null
        viewModelScope.launch {
            try {
                session = SelfedApi.login(username, password)
                if (driverName.isBlank()) driverName = username
                screen = Screen.Home
                loadShift()
            } catch (e: ApiException) {
                loginError = e.message
            } catch (e: Exception) {
                loginError = "Could not reach SelfED. Check your connection."
            } finally {
                loginBusy = false
            }
        }
    }

    fun skipLogin() { screen = Screen.Home }

    fun logout() { session = null; shift = null; shiftStatus = null; screen = Screen.Login }

    /** Fetches today's Amazon DSP shift (and route) from SelfED. */
    fun loadShift() {
        val s = session ?: return
        shiftStatus = "Loading shift…"
        viewModelScope.launch {
            try {
                var cur = s
                val result = try {
                    SelfedApi.todaysDspShift(cur)
                } catch (e: ApiException) {
                    if (e.code == "invalid_access_token") {
                        cur = SelfedApi.refresh(cur); session = cur
                        SelfedApi.todaysDspShift(cur)
                    } else throw e
                }
                shift = result
                shiftStatus = if (result == null) "No Amazon DSP shift recorded in SelfED today." else null
            } catch (e: ApiException) {
                shiftStatus = "SelfED: ${e.message}. Sign in again."
            } catch (e: Exception) {
                shiftStatus = "Could not load the shift. Check your connection."
            }
        }
    }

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
        Screen.Home, Screen.Login -> false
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
