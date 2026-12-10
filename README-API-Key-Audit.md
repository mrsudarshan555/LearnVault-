# API key और टोकन की जाँच (Phase 7, item 170)

लक्ष्य: key, proxy token, session किसी log/export/backup/monitor में न दिखे।

## कहाँ रहती है

- Gemini key: `Store.key` (`gkey`), app की private SharedPreferences में; page को कभी नहीं दी जाती।
- Server session: `Store.session`, `Vault.seal` से लपेटकर; key का काम `MainActivity`/`Ai.kt` में।
- Worker के AI provider keys: Cloudflare env/secrets (`GEMINI_API_KEY`, provider keys); APK में नहीं।

## क्या export/backup में जाता है

`backupNow()` में `pageState()` + `store.all()` + settings (`goal/lang/mode/voice/rtime`) जाते हैं; `pageState()` `noKey()` से key हटाता है। `gkey`, `sess2`, `iid` backup में नहीं।

PDF/chat/notes export में सिर्फ़ document का text जाता है; key नहीं।

## Logs

- `Ai.kt`/`MainActivity.kt` में key `Log.*` नहीं होती; errors में भी key नहीं छपती।
- Worker `console.log` में सिर्फ़ route/model/error; पूरा request body या key नहीं।
- Crash monitor सिर्फ़ `{kind, ms, line}` भेजता है: न text, न key, न uid।

## Monitor का सर्वर पक्ष

`POST /community/monitor` → `monitor(day, kind, ms, line, at)`; 20/IP/दिन; कोई message/uid column नहीं।

## दोबारा जाँचने के लिए

```bash
grep -R "Log\\..*key\\|println.*key\\|gkey" app/src/main/java/app/learnvault
grep -n "backupNow" -A12 app/src/main/java/app/learnvault/MainActivity.kt
grep -n "noKey\\|pageState" app/src/main/assets/index.html
```

## बची हुई सीमा

- Key plain SharedPreferences में है (Android app sandbox); root वाले फ़ोन पर पढ़ी जा सकती है। चाहें तो `Vault.seal` से encrypt कर सकते हैं, पर यह Phase 7 का ज़रूरी हिस्सा नहीं था।
- यह audit static है; Android runtime test यहाँ नहीं हुआ।
