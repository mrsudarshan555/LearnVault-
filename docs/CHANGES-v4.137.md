# v4.137: AI manager "Provider Hunter" (worker only; not deployed)
Done
- Admin > AI engine > AI manager > "Naye free provider jodo": sign-up link + paste key. The key is test-called first, then provider and models are added.
- 3 more providers in the list: SambaNova, Hugging Face, Z.ai (addresses not tried with a real key).
- Once a day: reads a public free-API list and shows unknown host names (names only, no keys sent; fetch not tried live).
- OpenRouter: only ":free" models are auto-added. A key or rate error no longer marks a model dead.
- tests/worker_agent_check.mjs: all pass (fake network).
Not done
- Automatic sign-up / key creation with Gmail + Chrome (deliberately left out).
- Kotlin items 3.1 to 3.7 of the prompt.
