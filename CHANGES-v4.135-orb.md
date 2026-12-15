# v4.135 Orb touch behaviour (NOT compiled, no Android SDK here)
Files: AskBubble.kt, assets/orb_overlay.html

1. Tap the orb: it flies down to the middle, just above a white bar (like ChatGPT live): [ + Ask Saathi ] [ mute circle ] [ black X circle ].
2. "+" opens a Claude-style white card: Live camera, Share screen (shows Stop when on).
3. Tap "Ask Saathi" in the bar: the typing box (now white too).
4. Touch anywhere else (or tap the orb again): bar closes and the orb slips into a black strip on the screen edge, like the phone's edge panel (small ring + app logo inside; ring orange, grey when muted, red on error, gently pulsing). Tap the strip: the orb comes out and flies to the bar. The strip can be dragged up/down along the edge. A dragged orb also docks into the strip when released.
5. Error: orb turns red (only place with a red colour), label says "Tap to reconnect", tapping the orb reconnects. Old toast that told you to press a Reconnect button that did not exist is fixed.
6. Orb colours: only the app's orange family (rainbow / green / cyan / purple removed). Muted = soft grey. Error = red.
7. "Connecting" word and "connected" toast removed: the user is not told about the wait.
Not done yet: photo cards floating out of the orb, sound effects.
