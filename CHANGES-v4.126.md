# LearnVault 4.126 — native port steps 4 to 7

## Assistant and connectors (step 4)
- Native Saathi chat screen: saved chats, new chat, history sheet, message bubbles, sending, file attachments (photo/PDF/audio up to 7 MB each), local chat search.
- Native Tools screen: every AI ability grouped, with switches saved in `Store.toolsOff` so the floating assistant obeys them too.
- Native Connectors screen: Claude key connect/check/disconnect, YouTube status, custom https connectors, icon-only switch.
- PDF ask/summarise remains a known gap (see below).

## Settings and profile (step 5)
- Real Settings tab: profile, premium, daily summary, study plan, flashcards, all notes, revision, assistant, tools, connectors, AI settings, focus, alarms, bedtime, app lock, reel counter, progress, theme, language, notifications, source apps, privacy, terms, about.
- Profile editing (name, bio, goal), premium screen, privacy and terms pages, installed source-app list.

## Study tools and focus (step 6)
- Focus timer with 15/25/50/90 minute blocks, breaks, strict mode, live countdown, FocusGuard rules.
- Alarms list/add/delete and alarm-permission screen.
- Bedtime on/off, bed and wake times, lock and alarm switches, skip tonight.
- App lock with installed-app picker; reel counter settings; speech language.
- Study plan and plan form; progress with 7-day chart, daily summary settings.
- Native Phase 8 tools: hub, flashcards, exam countdown, habits, glossary, highlights, doubts, prompts, canvas, insights, achievements, heatmap, timeline, mind map, library, chat search, ask-with-a-note, AI settings.
- Memory, Projects, Revision history and Activity pages.

## Community (step 7)
- Native Community tab with post, like, comment and delete. Posts are stored on this phone.

## Launcher (step 8, first part)
- The native Compose app is now the only launcher. The old WebView activity is kept only for legacy share/PDF work under the label "LearnVault Legacy".

## Known gaps
- PDF export still uses the old WebView print path (`Exporter`) until the last cleanup.
- The old WebView activity and its assets are still in the APK for legacy share/PDF use.
- Kotlin compile passed locally (`:app:compileDebugKotlin` BUILD SUCCESSFUL). APK packaging was not run.
