# PHASE 30 - widget like the design picture + full language list (v32)
- Launcher icon: full-bleed rounded PNG in mipmap-*; adaptive-icon XMLs removed (no more cropping).
- Widget: new layout (widget_lv.xml) from the design picture. Card = wide rounded rectangle (~2.57:1), 70 % of the widget box height, centred (15 / 70 / 15 weights).
  Sizes: numbers 31sp bold, Today and labels 15sp, Start/Stop button 37dp tall with 16sp bold text, status line 13sp (2 lines, right aligned), bottom row 47dp tall with 16sp text.
  New backgrounds widget_bg.png (light + night) taken from the picture's own gradient (peach / blue / green), rounded corners baked in.
- Widget words follow the language chosen on the "Your notes" page (Store.lang): WidgetText.kt. "Auto" = phone language. A language without a row there shows English. The widget refreshes as soon as the language changes (setCfg).
- "Your notes" page: the Language chips became one row; tap it and the whole list opens with a search box (index.html: LG, lgPicker). 40 languages. The Settings "Summary language" dropdown shows the same list (now scrolls).
- Ai.kt: any language from the list is written in its own script; script check added for Kannada, Malayalam, Punjabi, Odia, Urdu, Arabic, Persian, Hebrew, Russian, Ukrainian, Greek, Thai, Korean. Exported HTML/PDF gets dir=rtl for Arabic, Urdu, Persian, Hebrew.
- Not compiled, not tested on a phone. The widget picture was checked as an HTML copy in Chromium; the language list was checked in the real index.html in Chromium.
