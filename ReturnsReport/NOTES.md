# Project notes (read first)

## What SelfED is
"SelfED" (also spelled Selft / Selfed in chat) is the owner's own shift-tracking app for UK
self-employed delivery drivers; Amazon DSP is one supported provider (`amazon_dsp`).
- Source: `/home/andu/Projects/SelfEmployedDeliveryDriverUK` on the Linux server
  (GitHub: andu111/SelfEmployedDeliveryDriverUK). iOS (Swift), Android (Kotlin), PHP/MariaDB backend.
- API base: `https://supersort.uk/self-employed-driver/api/v1`, JSON `{ok, data}` / `{ok:false, error:{code,message}}`.
  - `POST /auth/login {username,password}` -> `data.tokens` (access 15 min, refresh 30 days, rotating).
  - `POST /auth/refresh {refresh_token}` -> `data.tokens`. Bad access token = `invalid_access_token`.
  - `GET /shifts?period=daily&anchor=YYYY-MM-DD&limit=50` (UK time). DSP shifts have a non-null `dsp` block.
  - `GET /shifts/{uuid}` -> `shift`, `route_points[]` (latitude, longitude, phase work|break, segment_start).
- No export/share feature and no public API keys: other apps log in as the driver.

## Returns Report app (this folder)
- Scanning: ML Kit only (QR + Code 128). Never use Scandit. Apple Vision if iOS is ever built.
- No secrets in this repo (public). The SelfED login uses the driver's own credentials.
- Report is not stored on the device (memory + cache only) until the owner says otherwise.
- Barcode rules (`BarcodeRules.kt`) and return reasons (`Model.kt`) are placeholders awaiting real labels.

## Access to the owner's Linux server
Remote Control runs there as a systemd user service `claude-remote` (WorkingDirectory ~/Projects).
Manage with `systemctl --user status|restart|disable --now claude-remote`.

## Amazon label (from a sample photo, Nov 2026)
Codes on the label are Data Matrix, not QR. ML Kit formats used: Data Matrix, QR, Code 128.
- PRIMARY: Data Matrix top-left of the white label, 2 letters + 10 digits (e.g. `UK` + number).
- FALLBACK: the two in-line Data Matrix codes at the bottom of the white label (same 16-char ID in both,
  shape `10 alnum _ 3 alnum _ 1 alnum`); only used if the primary isn't read within 2 s.
- IGNORE: advert QR (a URL), Code 128 `TD1`, 6-digit and `CPEX-...` codes.
Rules live in `BarcodeRules.kt` and come from ONE label: check more labels before relying on them.
Don't commit real label data (names, addresses, tracking numbers) to this public repo.

## Yellow "Customer Return" / collection label (sample, Dec 2026)
QR and Code 128 both hold the same ID: 3 letters + 9 digits (e.g. `HPU` + number). Treated as PRIMARY.
The scan screen also lists any other readable (non-URL) code so the driver can tap one when no rule matches.
