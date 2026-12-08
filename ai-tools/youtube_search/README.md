# `youtube_search`
समूह: **Connectors (YouTube)**

## क्या करता है
YouTube में खोजकर 6 वीडियो तक (शीर्षक, चैनल, लंबाई, लिंक) लौटाता है।

## कब चलाओ
- "YouTube पर X का लेक्चर ढूँढो"।

## कब मत चलाओ
- जब यूज़र ने कोई लिंक दे दिया हो, तब `youtube_video` चलाओ।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `query` | STRING | हाँ | खोज के शब्द |

## नतीजा
`{ok:true, results:[{title,channel,length,url}]}` या `{ok:false,error}`।

## सुरक्षा के नियम
सिर्फ़ youtube.com से पढ़ता है, कुछ बदलता नहीं। Settings > Connectors में YouTube बंद हो तो AI को यह टूल मिलता ही नहीं।

## उदाहरण
`youtube_search {query:"UPSC polity lecture"}`

## कोड कहाँ है
- चलाने वाला हिस्सा: `app/src/main/java/app/learnvault/Connectors.kt` (तैरता Saathi और ऐप दोनों इसे सीधे चलाते हैं)
- घोषणा: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS)
- Connectors पन्ना: `app/src/main/assets/index.html` (`BI`)

## अब तक के बग और सुधार
नया टूल (v4.97)। Kotlin में बना है और compile नहीं हुआ, पहले GitHub build चलाओ।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान)।
