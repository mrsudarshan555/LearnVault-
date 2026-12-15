# LearnVault v4.144 Changes

1. **Live API `googleSearch` + Function Calling Verified**
   - Confirmed against Google AI Studio Live API docs (`gemini-3.8-live`) that combining `googleSearch` with `functionDeclarations` in `tools` is officially supported.

2. **Ask Retry / Regenerate Attachment Persistence (`AskScreen.kt`)**
   - Added `savedFilesFrom()` to reload saved `lv_chat_img` images from disk when `lastFiles` is empty (e.g., after closing and reopening the Ask screen) so "Not finished. Try again" and "Regenerate" preserve attached images.

3. **Developer-Style Settings Folders & Search (`SettingsScreen.kt`)**
   - Organized Settings into 7 collapsible folder categories (`account_and_profile/`, `appearance_and_display/`, `ai_and_voice/`, `notes_and_tracking/`, `notifications_and_alarms/`, `privacy_and_backup/`, `support_and_bugs/`) with a top search bar and `BackHandler`.
   - Replaced hardcoded `Version 4.129` with dynamic `appVersionName(ctx)` in both `SettingsScreen.kt` and `HelpScreen.kt`.

4. **Direct Gmail Support & Bug Reporting (`SettingsScreen.kt`, `HelpScreen.kt`)**
   - Support / Complaints: `learnvaultsupport@gmail.com`
   - Bug Reports / Issues: `learnvaultofficial@gmail.com`
   - Opens the user's email app via `ACTION_SENDTO` (`mailto:`) prefilled with app version, Android version, and device model.

5. **APK Signature Tamper Guard + Looping MP3 Alert (`TamperGuard.kt`, `NativeShellActivity.kt`, `MainActivity.kt`)**
   - Verifies APK signing certificate SHA-256 against `EXPECTED_CERT_SHA256` at startup.
   - If modified/re-signed with an unauthorized key, loops `R.raw.focus_mode_end_sound` and blocks app entry.

6. **Jarvis Visual Explain & Non-Blocking Screen Marking (`InkOverlay.kt`, `ExplainOverlay.kt`, `ScreenExplain.kt`, `ReelWatcher.kt`, `P8Tools.kt`, `Ai.kt`, `AskBubble.kt`, `assets/ink/*`, `assets/draw/*`)**
   - Ported Jarvis's `InkOverlay`, `ExplainOverlay`, `ink.html`, `ink.js`, and `board.html` into LearnVault.
   - Re-themed 100% to LearnVault's palette (`#FF7A1A`, `#FFB27A`, `#FFD9C0`, `#F4F1EB`, `#0A0A0A`) and LearnVault's `orb_overlay.html`.
   - Removed tap-blocking/stalls during multi-item screen marking and added `read_screen_elements`, `mark_screen`, `explain_show`, `draw_board`, and `clear_screen_visuals` tools + `Ai.livePrompt` training.
