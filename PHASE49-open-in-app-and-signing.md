# Phase 49: Make PDF and open, auto-open new notes, own signing key
- Note page button now says "Make PDF and open" (the PDF opens inside LearnVault; Share is a button in the viewer).
- After "Get notes" from a link, the app waits for the AI note and then opens it by itself (not if you are typing, editing or in the PDF viewer).
- GitHub Actions builds assembleRelease signed with your own keystore from Secrets (KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_PASSWORD, KEY_ALIAS).
- Version: versionName 4.13, versionCode = 100 + GitHub run number (goes up by itself on each build).
- Ask your memory: the Ask button can no longer get stuck on "Thinking…" (error handling + 150 s timeout), keyboard closes and the page scrolls to the answer.
- Weak internet: AI calls now retry up to 3 rounds on network errors (waits 8 s, then 20 s).
- Daily auto PDF: each finished day's notes are saved in Downloads/LearnVault when the app opens (catches up 7 days, max 3 files per open). Settings row turns it on/off. Android 9 and older: asks for storage permission.
