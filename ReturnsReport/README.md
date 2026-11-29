# Returns Report (Android)

Daily report of parcels brought back to the depot.

**Flow:** Add parcel → scan QR / Code 128 → take photo → pick reason → optional comments →
repeat → **Create PDF & share** (WhatsApp, email, Drive… via the Android share sheet).

- Sign in with SelfED (optional): if the driver has an Amazon DSP shift today, the PDF also
  shows start, end, hours worked, break time and the recorded route on an OpenStreetMap map.
- The report lives in memory only; nothing is saved on the device yet (photos and the PDF are
  temporary files in the app cache, cleared with "New report").
- Accepted barcodes are configured in `BarcodeRules.kt`; return reasons in `Model.kt`.
- PDF layout is in `pdf/ReportPdf.kt`.

## Build
Open in Android Studio, or `./gradlew assembleDebug`. The GitHub Action
"Build Returns Report APK" also builds `app-debug.apk` and attaches it to the run.
