# Notes made on the phone (built, not yet checked on a real phone)
Status: `LocalLlm.kt` exists (MediaPipe LLM Inference, Qwen2.5-1.5B, ~1.6 GB download, RAM check, resume). The "On my phone" choice is in the engine sheet in index.html and `Ai.localGen` uses it.

Still open (nothing below can be tested in Chromium):
1. Fill `LocalLlm.MODEL_SHA256` with the real SHA-256 of the model file. Empty means the file is not checked. Better: also point MODEL_URL at a fixed revision instead of `resolve/main`.
2. Try it on a phone with 6 GB+ RAM: download, stop the app halfway and resume, kill the app just before the last step (HTTP 416 path), write a note, check Hindi/Hinglish quality (`tests/model-eval/run_eval.py` on a laptop first).
3. Check the fallback: if the local model fails or is too slow, the note must be made by Cloud.
