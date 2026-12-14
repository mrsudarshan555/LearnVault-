# v4.136 (fixed15) — Remind me chip, "+ New chat here"

Not compiled, not tested on a phone. Run CI first and send the log if there is an error.

## Done
- "Remind me" chip on the Note page and the video-note (Item) page, with the HTML sheet (In 1 hour / This evening 7 PM / Tomorrow 8 AM / In 3 days 8 AM / Next week 8 AM). Uses `NoteRemind.set`. (RemindSheet.kt, ItemScreen.kt, NoteScreen.kt; HTML `remindAsk`, index.html 2319)
- Project page: "+ New chat here". It opens Ask with a new chat that belongs to that project (`ScreenState.askProject`, `Chats.setProj`). (MemoryScreens.kt, AskScreen.kt, LvApp.kt; HTML `pnewchat`, index.html 4758)
- versionName 4.136.

## Not done
- "Ask Saathi to edit" (voice) chip on Note/Item.
- "This project remembers N things" card does not open the project memory yet.
- Everything else in LearnVault-next-session-prompt-2.md, section 3.

## Not checked on the phone
- Reminder notification shows at the chosen time (exact-alarm permission).
- New chat from a project shows up under that project's "Chats" and the Ask answers use that project's memory.
