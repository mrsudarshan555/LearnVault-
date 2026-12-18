# v4.158
- explain_show and draw_board no longer wait for the screen-share question. They draw LearnVault's own cards, so "what is rocket science" now shows at once. Only read_screen_elements and mark_screen (the real screen) still ask first (P8Tools.kt NEEDS_SHARE, and the AI instruction in Ai.kt).
- "Act first, talk after": for a show/explain/what/why/how request the model's first words are held back (at most 3.5 s; Live.kt holdSpeechUntilTool, armed from AskBubble.onUser) until its explain_show call arrives, so the drawing starts without chatter. The AI instruction now says the first output is the tool call, with no words before it.
- Ending the AI (orb closed, service stopped) now also clears the marks, cards and board (AskBubble.shutdownNow / onDestroy call ScreenExplain.clearAll). Before, the drawing belonged to ScreenExplain and stayed on screen.
- versionName and APPV set to 4.158 (they were still 4.155).
- Kotlin part not compiled here: build and check.
