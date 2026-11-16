# PHASE 18 - Note ab "Ray Dalio PDF" jaisa detail wala

Naya note ka dhancha (Ai.kt, DEEP prompt): saransh (4-5 paragraph) -> mukhya baatein (8-12) -> aage ki samajh (4-6 chhote heading, har ek me poori vyakhya) -> zaroori shabd (3-6) -> seekhkar kya karein (3-5 kaam).
- Jo baat video me nahi thi wo "Video ke alawa:" se shuru hoti hai; video ki shaky baat ho to naram bhasha me bata deta hai. Tokens 16000/12000.
- JSON me naye fields: sections[{h,p}], sh, todo[], th. Dono headings Gemini usi bhasha me deta hai jo note ki hai.
- MainActivity.kt: sections/todo/sh/th store hote hain. index.html: PDF/HTML/note screen me ye hisse aate hain (buildDoc + docView). Exporter.kt me badlav nahi (purane block types).
- Sirf title janne par sections/todo khaali rehte hain (guess nahi).

Test: Chromium me 5 alag nakli notes (nivesh, Python, neend, 1857, GST), light aur dark. Asli Gemini nahi chala (key/internet nahi), isliye Gemini kitna asli me ye dhancha follow karega ye phone par dekhna hai. Kotlin compile nahi hua.
