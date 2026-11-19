# PHASE52-glass-intro
पहली स्क्रीन पर काँच जैसा गोला (swipe up to enter) जोड़ा: app/src/main/assets/index.html में lvIntroStart (WebGL) + render() में introGo।
- गोला ऐप के अपने #bg ग्रेडिएंट को ही मोड़ता है (सफ़ेद डिस्क नहीं); सिर्फ़ नीला अर्धचंद्र रंग; बीच में कोई घूमने वाला एनिमेशन/टेक्स्ट नहीं; बुलबुले हटाए।
- कहीं भी टैप करने पर भी swipe हो जाता है। swipe के बाद पुराना साइन-इन दिखता है; "Continue with Gmail" बटन जुड़ा (sign:gmail)।
- WebGL न चले तो intro अपने-आप छूट जाता है। versionName नहीं बदला।
- जाँचा: Chromium (393x852) में; नहीं जाँचा: असली फ़ोन/WebView पर।
