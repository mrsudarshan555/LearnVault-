# `ask_claude`
समूह: **Connectors (Claude)**

## क्या करता है
यूज़र की अपनी Anthropic key से Claude से एक मुश्किल सवाल पूछता है और जवाब लौटाता है।

## कब चलाओ
- लंबी सोच, बारीक लिखाई, गणित, कोड की जाँच, या जब यूज़र कहे "Claude से पूछो"।

## कब मत चलाओ
- साधारण सवाल पर नहीं (Saathi खुद जवाब दे), और जब Claude जुड़ा न हो।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `question` | STRING | हाँ | पूरा सवाल, ज़रूरी संदर्भ के साथ |

## नतीजा
`{ok:true, answer}` या `{ok:false,error}` (गलत key, क्रेडिट ख़त्म, नेट नहीं)।

## सुरक्षा के नियम
key सिर्फ़ इसी फ़ोन में रहती है और सिर्फ़ api.anthropic.com को जाती है। Claude न जुड़ा हो तो टूल AI को दिखता ही नहीं।

## उदाहरण
`ask_claude {question:"Explain ..."}`

## कोड कहाँ है
- चलाने वाला हिस्सा: `app/src/main/java/app/learnvault/Connectors.kt` (तैरता Saathi और ऐप दोनों इसे सीधे चलाते हैं)
- घोषणा: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS)
- Connectors पन्ना: `app/src/main/assets/index.html` (`BI`)

## अब तक के बग और सुधार
नया टूल (v4.97)। Kotlin में बना है और compile नहीं हुआ, पहले GitHub build चलाओ।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान)।
