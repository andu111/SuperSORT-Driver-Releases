# SuperSORT Driver — Releases

APK release assets for the **SuperSORT Driver** Android app's in-app self-update.

On launch the app reads `https://supersort.uk/version-android-driver.json`
(`{ latestVersionCode, apkUrl, message }`). When `latestVersionCode` is newer than the
installed build it downloads the `apkUrl` from a release here and installs it.

## Publishing an update
1. Bump `versionCode` in `SuperSORTDriverAndroid/app/build.gradle.kts`.
2. Build a **signed release APK** — use the *same keystore every time*; Android rejects
   an update signed with a different key than the installed app.
3. Create a release here with tag `vX.Y` and upload the APK named `SuperSORTDriver.apk`, e.g.
   ```
   gh release create v1.0 SuperSORTDriver.apk \
     --repo andu111/SuperSORT-Driver-Releases \
     --title "SuperSORT Driver v1.0" --notes "Initial release"
   ```
4. Set `latestVersionCode` + `apkUrl` in `SuperSORT Web/public/version-android-driver.json`
   and deploy the site.
