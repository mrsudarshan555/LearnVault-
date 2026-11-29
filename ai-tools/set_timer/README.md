# `set_timer`
समूह: **अलार्म**

## क्या करता है
N मिनट बाद एक बार बजने वाला काउंटडाउन टाइमर। स्क्रीन बंद हो तब भी बजता है।

## कब चलाओ
- "10 मिनट का टाइमर", "20 मिनट बाद बताना"।

## कब मत चलाओ
- घड़ी के समय के लिए `set_alarm`।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `minutes` | INTEGER | हाँ | 1 से 1440 |
| `label` | STRING | नहीं |  |
| `speak` | STRING | नहीं |  |

## नतीजा
`{ok,id,minutes,rings_at,exact}`

## सुरक्षा के नियम
अलार्म जैसी ही सुरक्षा (दोहराव, "ruko" पर रुकना)।

## उदाहरण
`set_timer {minutes:10, label:"चाय"}`

## कोड कहाँ है
- `set_timer` case (JS) → `Alarms.set` (`at` = अभी + N मिनट)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.73)। पहले "10 मिनट बाद" के लिए AI को घड़ी का समय ख़ुद जोड़ना पड़ता था और ग़लती हो जाती थी।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
