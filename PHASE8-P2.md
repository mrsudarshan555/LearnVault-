# PHASE 8 - P2 Floating tracking overlay

Your answers: edge = right, counter = yes, phone = Android 9 (Oppo A21), videos vs reels = guess by length.

## What was added
- `TrackOverlay.kt` (new): the floating panel + edge handle (plain Android views, WindowManager, no new libraries).
- `Tracker.kt`: panel hooks, `NoteProgress`, the Videos / Reels filter; `CaptureService` (the foreground service) owns the overlay.
- `Store.kt`: saved settings (Videos on/off, Reels on/off, edge, handle height, "skip permission screen"), today's Good / Medium / Useless counts.
- `MainActivity.kt`: permission check + settings page, note progress steps.
- `index.html`: "Show the floating panel?" screen, Settings row "Floating panel", the Videos / Reels choice is now shared with the panel.
- Manifest: `SYSTEM_ALERT_WINDOW`. Version 8.0-p2-overlay.

## How it behaves
- Tracking starts -> if "Display over other apps" is off, the screen "Show the floating panel?" opens: Open settings (goes to LearnVault's own page; on Oppo it may be called "Floating windows"), Track without the panel, Not now.
- Panel opens first; it is a white rounded card on the right edge with: NOW (icon + title + "Writing note 60%" bar, or "Waiting for a video"), today's Good / Medium / Useless numbers, Stop tracking, Videos / Reels / Shorts chips (same setting as the home sheet, at least one stays on), Cut / Hide.
- Cut / Hide (or tapping any other app) slides the panel into the edge and leaves a thin handle. Tracking continues. Tap the handle or pull it inwards to open. Drag it up / down to move it; the height is remembered.
- Only the panel / handle area takes touches; everything else goes to the app below.
- Lock screen or a phone call (ringing / in call): the overlay is taken off the screen, and comes back afterwards.
- Stop tracking (panel, notification or app) removes the overlay completely.
- Battery: no timers while the screen is off; with the screen on one tiny check every 3 s (lock / call state). Panel text changes only when something happens; today's counts are read off the main thread, at most every 2 s.

## Things to know (honest limits)
1. Tracking hears sound only, so it cannot see the screen. "Video or reel" is a guess: a piece that reaches the 60 s cap (or continues one) = Video, a short single piece = Reel / Short. Turning one off skips those pieces (not counted, no note).
2. NOW shows a kind icon (play = video, bolt = reel) and the title, not a real thumbnail or the app's icon: the sound does not tell which app plays it.
3. Gemini does not report progress, so the bar moves in real steps: heard 15 -> details 35 -> sent to AI 60 -> note ready 100. It says why when no note can be written (no key, no internet).
4. The panel's button is Stop. Because Stop removes the overlay (your point 5), "Start" is done from the app's home button, not from the panel.
5. Notes are written by the app while it is alive (existing behaviour), so with the app fully closed the bar will say "Waiting".
6. "PDF" progress is not shown: the PDF is made once a day, so the bar follows the note.

## NOT tested here
Nothing was compiled or run: this workspace has no Android SDK, no Kotlin compiler and no internet. The page script passes a JavaScript syntax check only. Expect that a first build may need small compile fixes: send me the error text.
Untested on a real phone: the permission page on ColorOS, handle drag / pull feel, slide animations, outside-tap to tuck in, lock screen / call hiding, the Android 9 window type.

## Test on the phone (Oppo A21, Android 9)
1. Install the new APK (build as before: GitHub Actions). Open LearnVault.
2. Settings -> Tracking and notes -> "Floating panel" should say Off. Tap it: the Android page opens. Switch on, press Back. After returning it says Allowed.
3. Home -> Get started (or Start tracking). If the speech model is missing, download it. Allow the microphone and "Start now". You should now see the white panel on the right edge.
4. Panel check: NOW says "Waiting for a video", three numbers, Stop tracking, Videos and Reels / Shorts both dark (on), Cut / Hide.
5. Tap Cut / Hide: the panel slides into the right edge, a thin handle stays. The notification still says tracking.
6. Drag the handle up and down: it follows the finger. Let go, close LearnVault, start tracking again: the handle is at the same height.
7. Tap the handle: the panel opens. Tuck it, then pull the handle towards the left: the panel opens too.
8. Open YouTube / Instagram: tap somewhere outside the panel: it tucks in and the tap still works in the app. Scroll the app normally: nothing is blocked except the small handle area.
9. Play a 20 to 40 s reel with the panel open: NOW should show a bolt, "Reel / Short", and the bar moves to 100 ("Note ready"), then returns to "Waiting" after about 5 s. The Good / Medium / Useless numbers change (a Gemini key is needed in Settings).
10. Play a video for over 1.5 min: icon is a play triangle, "Video". 
11. In the panel turn Videos off. Play a long video: it is not counted. Open the home "What should we track?" (Stop, then Start tracking): Videos is off there too. Try to turn both off in the panel: the last one stays on.
12. Lock the phone: no overlay on the lock screen. Unlock: the overlay is back. Call yourself from another phone: while it rings or is in a call the overlay is gone, back after.
13. Press Stop tracking in the panel: panel and handle both disappear at once, notification gone. Also test Stop from the notification and from the home button.
14. Take back the permission (Settings -> Floating panel -> switch off) while tracking is on, then Start tracking again: it asks again, and "Track without the panel" starts tracking with no overlay.
15. Leave it tracking with the screen off for 10 minutes and check the battery graph: it should not stand out.
