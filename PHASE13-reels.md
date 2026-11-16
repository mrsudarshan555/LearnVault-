# PHASE 13 - Reel counter (Accessibility)
New: Reels.kt (ReelSessions), ReelWatcher.kt, res/xml/reel_watcher_config.xml, strings, manifest service.
Changed: Tracker.kt (pieces carry their time; words go to the reel that was on screen; junk with <3 words dropped), MainActivity.kt (reelWatchOn, openAccessibility), index.html (Reel counter row + disclosure + privacy line).
One reel = one item = one Gemini note (5 s grace for late words). Swiped past (<2 s, no text) = removed. Ads ignored.
Not compiled here: run ./gradlew assembleDebug, then test on phone (see REEL_COUNTER_PROMPT.md section 4).
