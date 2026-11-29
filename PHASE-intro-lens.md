# Intro lens + splash (from v4_63)
Done
- Start of the swipe is as it was before (wide lens at the bottom); the lens still keeps shrinking as it rises.
- At the end the glass fades to opacity 0 and only the logo stays (logo grows slightly as the glass fades).
- "Welcome to LearnVault" replaced by "A new era of learning is here." (same place, size and look as the reference; fades out while you swipe).
- Splash background = app background (#F7F6F4, night #000000) so the logo flows into the intro.
Not done / not checked
- Kotlin and the real splash were not built or run here; check on the phone. Checked only in Chromium (software WebGL).
- Lens: start as before; then size and height follow the table measured on the reference video (radius .46W down to the small final disc, centre rising to the logo spot).

## Update: glass look + text inside lens
- Lighter glass fill, thinner rim, soft shadow.
- Blue arc low in lens from first touch, fades by ~14-21% swipe.
- Logo text travels inside the lens (flipped, chromatic fringes), flips upright at 30% swipe, then hands off to the real logo.
- Wavy rainbow rim while lens shrinks; lens fades to opacity 0 at the end, only logo remains.
- Tested only in Chromium software WebGL; Kotlin/splash not compiled or tested on a phone.

## Update: glass intro removed
- User asked to remove the whole glass-lens intro. `INTRO=false`: app opens straight to the sign-in screen. Lens code kept dormant (not run).

## Update: glass removed, logo kept
- Glass lens invisible (uOp=0). Logo is always visible: starts at bottom, rises/shrinks with the swipe, opening text fades, headline + sign-in appear.

## Update: simple subtitle + draggable logo
- Text under "LearnVault" (.hero2.serif): plain sans (Inter/system) 18px, lower (margin-top 16px).
- Logo follows the finger sideways during the swipe (dxo), springs back to centre on release / fades out of effect near the end.
