# PHASE 20 - Home-screen widget (4 x 2)
Files: LvWidget.kt (new), res/layout/widget_lv.xml, res/xml/lv_widget_info.xml, res/drawable/w_*.xml, drawable-nodpi/widget_bg.png + widget_logo.png, drawable-night-nodpi/widget_bg.png (dark), values(-night)/widget_colors.xml, manifest receiver.
- Shows today's Videos / Reels / Shorts, Start tracking / Stop (orange), a status line in English, then "अपनी मेमोरी से पूछिए" (with the flower logo) / Link / Notes.
- Background = the same soft peach / blue / green as the format page (a picture; light and dark versions).
- Ask: opens the app and starts the Live talk. Link: opens the app on the "add a link" (counting) screen. Notes: opens the Notes tab.
- Start on Android 10+: opens the app and goes through the normal tracking steps. Start on Android 9 and older: tracking = the Reel counter (Accessibility). If it is not enabled, the button opens the Accessibility settings; once enabled, Start / Stop switches the counter on / off from the widget (Store.watch; ReelWatcher respects it).
- The widget refreshes when an item is added or removed, when tracking starts or stops, and every 30 min.
- Also fixed: the in-app PDF viewer's Back button check (window.PV was the voice object).
Not compiled, not tested on a phone. Add the widget: long-press the home screen > Widgets > LearnVault.

## v21: Start सीधे होम स्क्रीन से + स्वागत सिर्फ़ एक बार
- विजेट का **Start tracking** अब ऐप नहीं खोलता। पारदर्शी `QuickStartActivity` होम स्क्रीन पर ही notification, mic, "Display over other apps" और screen-capture की इजाज़त माँगकर tracking चालू करती है और बंद हो जाती है। Android इजाज़तें याद रखता है, इसलिए दोबारा सिर्फ़ screen-capture वाला सवाल बचता है।
- Android 9 या पुराना, या speech model न हो: पहले की तरह ऐप खुलता है।
- AI का "LearnVault में आपका स्वागत है..." अब सिर्फ़ **पहली बार** बोलता है (फिर कभी नहीं)।
- Kotlin compile नहीं किया और फ़ोन पर नहीं चलाया। JS Chromium में जाँचा।

## v22: Android 9 पर Stop असल में रोकता है
- पहले Stop सिर्फ़ एक फ़्लैग बदलता था और service उसे 3 सेकंड बाद देखती थी; खुला हुआ reel और उसकी जाँच चलती रहती थी।
- अब Stop दबाते ही service तुरंत रुक जाती है: स्क्रीन पढ़ना बंद, खुला सेशन चुपचाप बंद, आगे की कोई जाँच नहीं। Accessibility की इजाज़त चालू रहती है, इसलिए दोबारा Start एक टैप में चलता है।
