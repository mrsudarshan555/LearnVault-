# PHASE45-signin-swipe
साइन-इन/onboarding पर स्क्रीन खिसकने का बग (fix-pack 01): .obblob 28% चौड़ा था और रोक सिर्फ़ body पर थी।
बदला: index.html में html,body{overflow-x:hidden;max-width:100%;overscroll-behavior-x:none}, .ob{overflow:hidden;max-width:100vw;touch-action:pan-y;contain:paint}, viewport meta में user-scalable=no।
जाँचा (Chromium, 393px, मोबाइल इम्यूलेशन): पहले scrollWidth 448 और 300px खींचने पर scrollX 55; अब 393 और 0। रंगीन बैकग्राउंड जैसा था वैसा।
नहीं जाँचा: असली फ़ोन/WebView पर।
