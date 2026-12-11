# BUILD_NOTES.md — native (Compose) port

**NOTHING IN THIS PORT HAS BEEN COMPILED.** The sandbox has no Android SDK and no kotlinc. Run the GitHub build (`Build APK`) first and send me the error log if it is red; I fix compile errors from the log.

## What step 1 added (v4.124)
- Gradle: Compose BOM 2024.09.03, compiler extension 1.5.14 (made for Kotlin 1.9.24), activity-compose 1.9.3, navigation-compose 2.8.3, lifecycle 2.8.7, coil-compose 2.7.0. No Material3 (the look is custom).
- `NativeShellActivity` = the Compose app. It is a **second launcher icon "LearnVault Native"**. The old WebView app is untouched and still works, so no user data is at risk during the port. The last port step makes it the only launcher.
- `ui/theme`: `LvColors` (light + dark, copied from the CSS variables), `LvTheme`, `ThemeState` (reads/writes the same pref `lv_native/bar_theme`), `LvFonts`, `LvType`.
- `ui/icons`: 30 icons from the old `P{}` table as ImageVectors (generated, `tools/gen_lv_icons.py`).
- `ui/components`: `BottomNav` (Home / Library / Community + Ask button), `lvClick` (press scale).
- `ui/LvApp.kt` + `ui/Routes.kt` + `ui/screens/Stubs.kt`: navigation shell. Home shows a temporary list of all 47 pages; tap one to open its empty screen. Settings icon top-right opens the Settings tab.
- `data/LegacyMigration.kt`: one-time hidden-WebView read of the old `localStorage` (`lv`, `lvposts`, `lvmem`, `lvwelcomed`) into `filesDir/legacy_localstorage.json`. The old storage is not touched. Step 2 turns that file into the new store.
- Fonts: `res/font` has Inter (WOFF converted to TTF, Android cannot load WOFF) and Noto Serif. The old page asked Google Fonts for *Instrument Serif*; there is no bundled copy, so Noto Serif stands in. **If you want the exact serif, send the Instrument Serif .ttf and I add it.**

## What step 2 added (v4.124, same version)
- `data/`: `LvState` (= the page's `S`), `LvStateStore` (atomic file `lv_state.json`, imports the old `lv` key once), `Repo` (StateFlow + background write), `Srs`, `Tags`, `DaySummary`, `DayStats`. Details: `docs/DATA_LAYER.md`.
- `LegacyMigration` now dumps **every** localStorage key (the old page uses about 25, not 4 as step 1 assumed). Fixed in this step.
- `NativeShellActivity` starts `Repo` only after the migration finished. 5 failed migrations in a row = native app starts empty (old app + its data stay untouched).
- JVM tests in `app/src/test`: they compare the Kotlin code with golden files made by the ORIGINAL JavaScript (`tests/golden/gen_golden.mjs`, run with Node, no browser). CI runs `gradle testDebugUnitTest`.

## Compile risks to look at first (in this order)
0. Step 2: `Repo.kt` (coroutines Channel/StateFlow), `LvState.kt` (org.json API), the tests (`org.json:json` on the test classpath). If a test fails, the message names the case (`case 12 q={...}`) so the JS and Kotlin values can be compared.
1. `ImageVector.Builder.addPath(...)` named arguments and `addPathNodes(...)` in `LvIcons.kt` (Compose 1.7 API).
2. `Modifier.shadow(..., ambientColor, spotColor)` in `BottomNav.kt`.
3. `LvTheme` is both an `object` and a `@Composable fun` (same pattern as `MaterialTheme`). If the compiler complains, rename the function to `LvThemeHost`.
4. Compose compiler 1.5.14 with Compose 1.7 libraries: if the build says the compiler version is incompatible, lower the BOM to 2024.06.00.
5. R8 (`isMinifyEnabled`): if the release app crashes on start but debug works, build once with `-PnoShrink=true`.
6. Edge-to-edge: `statusBarColor`/`navigationBarColor` are deprecated on API 35+ (warning only).

## Things to check on the phone (step 1)
- Two icons appear: "LearnVault" (old) and "LearnVault Native" (new). The native one opens instantly with the splash, then the Home list.
- Bottom bar looks like the old one (pill buttons, selected one shows its label, round Ask button). The spacing is taken from the CSS but **approximate** until compared side by side.
- Light and dark follow the phone; Settings > Appearance choice of the old app is read from the same pref.
- Migration: install over a phone that has the old version with data, open "LearnVault Native" once, then check that `files/legacy_localstorage.json` exists (needs a debug build / adb). If the WebView cannot read the old origin the flag stays unset and it retries on the next launch.

## Unchanged on purpose
CI (`.github/workflows/build.yml`), the Playwright/Python checks, `secure/*.bin` assets and `WebViewAssetLoader` all stay until step 8, because the old app still ships.
