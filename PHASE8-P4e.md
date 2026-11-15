# PHASE 8 - P4e (speech model inside the app, smaller app)

## What changed
- build.gradle.kts: `abiFilters arm64-v8a + armeabi-v7a` (Vosk and JNA no longer carry x86 / x86_64 libraries: the app gets much smaller, probably about half).
- build.gradle.kts: task `fetchVoskModel` downloads the Hindi model (vosk-model-small-hi-0.22.zip, about 40 MB) at BUILD time (GitHub Actions has internet) into app/src/main/assets and packs it uncompressed into the APK. If the build machine is offline the build still works and the app uses the in-app download as before.
- Transcriber.kt (Models): the bundled model is unpacked once on first start (a few seconds, offline). It is unpacked into a temp folder and moved in place only when complete.
- The in-app download (English, or Hindi when not bundled) is now resumable: it continues where the internet dropped, 4 tries, 60 s timeout, a broken file is deleted.
- MainActivity: unpack runs quietly at app start; hasModel / startTracking count the bundled model as ready.
- Version 8.3-bundled-model.

## Expected size
Before: about 40 MB. After: probably about 20 MB for the app plus about 40 MB model = about 60 MB. Real number: look at the APK after the first build.
Do NOT add the .zip to git (it is fetched at build). Add `app/src/main/assets/*.zip` to .gitignore.

## Not tested
Not compiled, not run (no Android SDK, no internet to Vosk here). Please test on Android 12: install, Home -> Get started -> Start: it must NOT ask to download. Send me the Gradle error text if the build fails.
## Later (for Play Store)
Other languages: on-demand asset packs, one per language. Languages Vosk does not have: Gemini listening mode with the learner's consent.
