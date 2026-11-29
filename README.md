# Granny Mod Studio (Android)

Native Android starter project in Kotlin.

## Current prototype
- Import APK, XAPK or ZIP through Android's file picker.
- Extract ZIP-based packages into app-private storage.
- Categorize common code, image, audio, model, animation and configuration file types.
- Export extracted project files as a ZIP using Android's document picker.
- ZIP path traversal protection during extraction.

## Important limitations
This is an initial working foundation, not yet a full APK mod/rebuilder. APK files are ZIP containers, but changing resources and producing an installable APK requires resource-aware editing, rebuilding, alignment and signing. XAPK can contain multiple APKs and OBB data; this prototype extracts the container but does not install or rebuild split packages. It does not decompile DEX into editable source code or convert proprietary model/animation formats.

The app uses Android's Storage Access Framework. The user chooses where to save exports; Android does not allow silently writing to arbitrary folders. Choose `Download/Granny mods` in the save dialog.

## Build
Open this project in Android Studio (Giraffe or newer), sync Gradle, then build `app` > `assembleDebug`.

GitHub Actions workflow builds a debug APK on pushes and pull requests.
