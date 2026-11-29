# `set_lock`
समूह: **फ़ोन लॉक**

## क्या करता है
फ़ोन को बार-बार लॉक करवाता है ताकि ध्यान बना रहे। तीन नियम: `duration` (अभी से N मिनट), `daily` (हर अनलॉक पर, from से to तक, चुने वारों में), `reels` (आज limit रील गिनने के बाद minutes के लिए)।

## कब चलाओ
- यूज़र ने साफ़ "हाँ" कहा हो, और AI ने पहले बता दिया हो कि कब लॉक होगा और कैसे रुकेगा।

## कब मत चलाओ
- यूज़र की सहमति के बिना कभी नहीं।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `type` | STRING | हाँ | duration / daily / reels |
| `minutes` | INTEGER | duration, reels | 1 से 1440 |
| `from` | STRING | daily | `HH:mm` |
| `to` | STRING | daily | `HH:mm` (आधी रात पार हो सकता है) |
| `days` | ARRAY | नहीं | daily के वार, खाली = रोज़ |
| `limit` | INTEGER | reels | 1 से 500 |

## नतीजा
`{ok:true}` या error का कारण।

## सुरक्षा के नियम
ऐप में लॉक हमेशा सख़्त (strict) है: चालू होने पर रोका, छोटा या बदला नहीं जा सकता। बाहर निकलने का एक ही तरीक़ा है: "I need to stop this lock" दबाओ, 2 मिनट रुको, पुष्टि करो। आपातकालीन कॉल, डायलर, घड़ी का अलार्म, Settings और LearnVault ख़ुद कभी लॉक नहीं होते।

## उदाहरण
`set_lock {type:"duration", minutes:45}`

## कोड कहाँ है
- `StudyLock.setDuration/setDaily/setReels` (`StudyLock.kt`)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
v4.76: `duration` लॉक 12 घंटे या उससे ज़्यादा का हो तो स्क्रीन पर पुष्टि पूछी जाती है (पहले AI की बात पर ही लग जाता था; `index.html` में पुष्टि का कोड मर चुका था)।
v4.73: निर्देश में अब "strict बंद करो" जैसी झूठी बात नहीं है।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
