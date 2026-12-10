# LearnVault: फेज 7 README (सीखने की समझ, PDF/नोट और आख़िरी सफ़ाई)

**मक़सद:** नोट, quiz, trick, PDF को मेमोरी से जोड़ना; SRS, चुनौती, क्रैश-निगरानी और रिलीज़ की जाँच।

**इस फेज में:** 24 बातें (151–175, 207–211)। यह आख़िरी फेज है।

## हो गया

| # | बदलाव |
|---|---|
| 151 | चैट/नोट के `save_new_note` में पुराने `STYLE` नियम (शुरुआती वाक्य, छोटे पैराग्राफ़, मुख्य बातें, कठिन शब्द) पहले से चल रहे हैं |
| 152 | नोट/PDF/photo/trick/quiz सब `Ai.memTail()` से मेमोरी पढ़ते हैं; hacking/coding जैसे लक्ष्य पर ज़ोर बढ़ता है |
| 153 | हर नोट पर `AUTOTAG` से विषय + रुचि के टैग अपने आप; यूज़र के टैग कभी नहीं मिटते; `autoTagAll()` पुराने नोट भी भरता है |
| 154 | नोट पेज पर **“Revise this note today”** बटन: quiz बनाता है और सीधे Revise में ले जाता है |
| 155 | `dueList()` पहले मेमोरी-कमज़ोर टॉपिक, फिर ज़्यादा बार ग़लत, फिर जल्दी due; `memWeak()` में ग़लती + मेमोरी का वज़न |
| 156 | Quiz prompt में स्तर: beginner को recall/one-step, advanced को application/edge case |
| 157 | Trick prompt में पसंद (कहानी/जगह/अक्षर/rhyme) पहले; hacking/coding में command/code, exam में exam-language |
| 158 | PDF के आख़िर में **“Next step / अगला कदम / Agla kadam”** और पहला `todo` |
| 159 | PDF न बने तो अपने आप `.txt` में सेव (`Exporter.export` fallback) और साफ़ संदेश |
| 160 | फ़ाइल नाम साफ़: title + `_yyyy-MM-dd`, Hindi matras सुरक्षित; पुरानी फ़ाइलें भी remove-match से साफ़ |
| 161 | बड़े वीडियो नोट का progress पहले से; PDF नोट अब background में चलता है और “Writing note…” दिखाता है |
| 162 | `get_daily_summary`/`lvSumData()` में `memory_line`, जैसे “Today: 2 notes on #hacking”; summary page पर एक लाइन |
| 163 | Home पर Today (focus bar + streak) और Goals in progress की अलग पट्टियाँ; Chat साफ़ |
| 164 | पहली बार खुलने पर एक बार “New: daily challenge…” परिचय (`S.cfg.p7intro`) |
| 165 | आवाज़ prompt में नाम और लहजा (serious/friendly) मेमोरी से; `memProfile` पहले से जुड़ा |
| 167 | `tests/phase7_check.py`: auto-tag, PDF Next step, daily-summary memory line, memory-weak dueList |
| 170 | `README-API-Key-Audit.md`: key logs/export/backup में नहीं; monitor में सिर्फ़ kind/ms/line |
| 174 | अनुपयोगी `InstrumentSerif-Regular.ttf` और build-time fetch हटाया; सिर्फ़ ज़रूरी Inter/Noto Serif assets |
| 175 | `CHANGES-Phase7.md` + `CHANGES-v4.115.md`; हर फेज/संस्करण की सूची |
| 207 | SRS अब मेमोरी से: `memWeak()` में पसंदीदा/कमज़ोर विषय का वज़न, `dueList()` उसे पहले उठाता है |
| 208 | Home पर 2–3 अलग goal bars (tags के हिसाब से), साथ Today focus bar |
| 209 | Home पर **5-minute challenge** कार्ड; weak topic से छोटा काम, chat sheet में |
| 210 | Settings > Privacy में **Anonymous crash reports** स्विच (डिफ़ॉल्ट बंद); सिर्फ़ error/time/line, कोई पाठ/uid नहीं; Worker `/community/monitor`, 20/IP/दिन |
| 211 | `README-Release-Checklist.md`: टेस्ट, Android 9, CHANGES, zip, README |

## PDF/नोट और भाषा

- PDF अब title + तारीख़ से सेव होता है; `SKILL` docs के लिए `SKILL_YYYY-MM-DD`.
- PDF fallback पर share intent `.txt` का होता है, message बताता है कि PDF नहीं बना।
- “Next step” अंग्रेज़ी/हिंदी/Hinglish में; बाक़ी भाषाओं में अंग्रेज़ी fallback.

## टेस्ट की स्थिति

- `node --check worker_admin_v2.js` — पास
- `node --no-warnings tests/worker_community_check.mjs` — **ALL OK** (monitor सहित)
- `node --check app/src/main/assets/community2.js` — पास
- HTML के सभी `<script>` ब्लॉक Node `new Function` से — **JS OK**
- `tests/phase7_check.py` लिखा और `py_compile` पास; Termux पर Playwright/Chromium नहीं है, इसलिए चलाया नहीं जा सका
- `tests/srs_check.py` भी Playwright की वजह से यहाँ नहीं चला

## जो अभी नहीं/सीमित है

- Android build, PDF print, background PDF नोट, Billing और Android 9 runtime यहाँ verify नहीं हुए (Gradle compile 10 मिनट में पूरा नहीं हुआ, अटक गया)।
- Playwright UI suite Termux पर blocked (`Unsupported platform: android`, कोई Chromium binary नहीं)।
- Crash monitor endpoint बिना login भी सीमित रूप से खुला है (सिर्फ़ 20/IP/दिन, कोई text नहीं); चाहें तो आगे signed-only कर सकते हैं।
- Cost sheet में असली model prices भरने हैं; वे समय के साथ बदलते हैं।

> 📦 **फेज 7 पूरा होने पर:** `README-Phase7.md` ज़िप में है; यही आख़िरी फेज है।
