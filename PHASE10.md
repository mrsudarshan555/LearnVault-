# PHASE 10 - Settings का dropdown, आवाज़ का sample, PDF का title

## 1. Settings: डिब्बा ऊपर आता है, नीचे का कुछ नहीं खिसकता
- पहले खुला डिब्बा नीचे वाली पंक्तियों को धकेल देता था। अब वह उनके **ऊपर तैरता** है (साया, साफ़ पीछे)। नीचे की पंक्तियाँ अपनी जगह रहती हैं (Chromium में नापा: जगह 0 px बदली)।
- पंक्ति दबाओ -> डिब्बा खुलता है। किसी विकल्प पर दबाओ -> चुन लिया और डिब्बा तुरंत बंद। कहीं और दबाओ -> तुरंत बंद। वही पंक्ति दोबारा दबाओ -> बंद।
- नीचे जगह कम हो तो पन्ना अपने-आप थोड़ा ऊपर खिसकता है ताकि पूरा डिब्बा दिखे।
- यह सब पर लागू है: PDF time, Summary language, Notes format, Saathi voice, Tracking speech language, Profile mode, Revision reminder, Theme। (तुम्हारा learnvault.html असल में v9 का ही page था, बस तस्वीरें अंदर जुड़ी थीं।)

## 2. Saathi voice: असली आवाज़ + हिलती पट्टियाँ
- आवाज़ पर दबाओ -> वह चुनी जाती है, वही आवाज़ बोलती है और उसी पंक्ति में 7 पट्टियाँ आवाज़ की तेज़ी के साथ सचमुच हिलती हैं। डिब्बा खुला रहता है ताकि दूसरी आवाज़ सुनकर तुलना कर सको। कहीं और दबाओ -> आवाज़ रुकती है और डिब्बा बंद।
- बोला जाने वाला वाक्य Summary language से: Hindi/Auto = "LearnVault में आपका स्वागत है", English = "Welcome to LearnVault", Hinglish = "LearnVault mein aapka swagat hai"।
- Gemini की speech (gemini-3.8-flash-tts, वह न चले तो gemini-3.1-flash-tts-preview) से बनती है, इसलिए **Gemini key और पहली बार internet** चाहिए। एक बार सुनी आवाज़ फ़ोन में रखी जाती है, फिर बिना internet चलती है। Key न हो / internet न हो तो साफ़ संदेश आता है।
- Kotlin: Ai.tts, MainActivity.previewVoice / stopPreview / playPreview।

## 3. PDF का title: format वाले नमूने जैसा
- नमूने में title 17, सारांश जैसे heading 12.5, पाठ 11.5, meta 10.5, footer 9.5 है। PDF में पाठ 11 pt ही रखकर वही अनुपात लगाया: title 16.3 pt (पहले 24), heading 12 (पहले 15), meta 10, footer 9। Title "आधा-मोटा" serif में, नमूने जैसा।
- फ़ॉन्ट: नमूना Instrument Serif है। Build के समय वह फ़ॉन्ट अपने-आप डाउनलोड होकर ऐप में जाता है (gradle task fetchTitleFont)। न मिले तो फ़ोन का serif इस्तेमाल होता है। हिंदी अक्षर दोनों जगह फ़ोन का serif देवनागरी फ़ॉन्ट लेते हैं।

## नहीं परखा (सच-सच)
- Kotlin कुछ भी compile या फ़ोन पर नहीं चला (यहाँ Android SDK नहीं)। Page Chromium में light + dark में परखा।
- आवाज़ असली Gemini से नहीं बजी (यहाँ internet/key नहीं): Chromium में नकली आवाज़ से पट्टियाँ परखीं। TTS का सटीक request Google के docs से लिया है; अगर पहले model पर error आए तो नाम बदलना पड़ सकता है (Ai.kt, tts)।
- PDF असली बनाकर नहीं देखा; अनुपात गणित से निकाले हैं।
- fetchTitleFont का GitHub पता अनुमान पर है (ofl/instrumentserif/InstrumentSerif-Regular.ttf); गलत हुआ तो build चलता रहेगा, बस फ़ॉन्ट serif पर लौटेगा।

## फ़ोन पर जाँच
1. Settings -> Theme दबाओ: डिब्बा ऊपर तैरे, नीचे की पंक्तियाँ न हिलें। Dark चुनो: बंद + थीम बदली। 2. Summary language दबाओ, फिर बाहर कहीं दबाओ: बंद। 3. Saathi voice -> Puck: आवाज़ बोले, पट्टियाँ हिलें; Kore दबाओ: आवाज़ बदले। बाहर दबाओ: आवाज़ रुके। Language Hindi/English बदलकर फिर सुनो। 4. Airplane mode में वही आवाज़ दोबारा: बजनी चाहिए (अगर एक बार सुनी हो)। 5. किसी नोट का PDF बनाओ और Format वाले नमूने के पास रखकर title का साइज़/अंदाज़ मिलाओ।
