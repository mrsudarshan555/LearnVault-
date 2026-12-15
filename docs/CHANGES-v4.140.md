# v4.140 (fixed23). Not compiled, run CI.
Live talk: pictures like the ChatGPT live screen (from the screenshots; there was no HTML for this).
| what | now |
|---|---|
| "+" > Take a photo (during live) | a camera card rises from the bottom: back (left), round shutter (middle), flip (right, the dots button) |
| shutter / "+" > Photos and files (images only while live) | the picture goes to Gemini Live (sendImage + one short text) and flies up as a tilted card; up to 5 pile up, newest on top |
| orb | shrinks and parks at the bottom (like the ChatGPT screen) while pictures are shown; "Listening" text hides |
| text typed during live | now goes to the live talk (sendText), not to the separate text chat |
| live ends | the pile and the camera card go away |
Files changed: AskScreen.kt only.
Not checked on phone: shutter frame size (about 960 px wide, from CameraFeed.still()), the fly-up animation, the camera card over the half sheet.
Not done: files other than pictures cannot be sent while live (Gemini Live takes pictures and audio only).
