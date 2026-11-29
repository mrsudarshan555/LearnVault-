# Notes made on the phone (not built yet)
Why not built: needs a real phone with 6 GB+ RAM to test, and a model file (500-1500 MB). Chromium here cannot run it.
Steps when you have such a phone:
1. Run tests/model-eval/run_eval.py with gemma2:2b and qwen2.5:1.5b on a laptop. Pick the one whose Hindi/Hinglish notes you accept.
2. Add MediaPipe LLM Inference (com.google.mediapipe:tasks-genai) to app/build.gradle.kts.
3. Download the model (.task file) to the app's private folder, same way as the speech model (resume, Wi-Fi only option, runs in background).
4. In Ai.analyze(): if engine=="local" and the model file exists, call the local model with the same prompt; if it fails or is too slow, fall back to Cloud.
5. In the Cloud/phone dialog (engSheet in index.html) enable the "On my phone" button only when the model file exists, and show RAM check (ActivityManager.MemoryInfo.totalMem >= 6 GB).
