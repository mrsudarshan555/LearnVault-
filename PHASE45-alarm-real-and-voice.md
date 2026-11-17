# PHASE45 - real alarm + the alarm speaks (file 08)
Changed (Kotlin, NOT compiled here - no Android SDK; only a syntax check with the Kotlin parser passed):
- Alarms.kt (new): single alarms {time, date | days 1=Mon..7=Sun | at, label, speak}; setAlarmClock for the next one; AlarmReceiver; snooze copy.
- AlarmService.kt (new): foreground service (mediaPlayback) - sound on the ALARM stream, vibration, wake lock, full-screen notification, Stop / 5 min later, stops itself after 3 min. AlarmActivity: screen over the lock screen.
- AlarmVoice.kt (new): sentence in the chosen language (name + subject + today's topic, said twice); Ai.tts -> WAV saved in filesDir/alarm_audio for the next 7 days (made when an alarm/routine is saved, on app start, when the name or mode changes); chain: Gemini file -> phone TextToSpeech -> default alarm ringtone.
- StudyPlan.kt: uses setAlarmClock (Alarms.setClock) and the new service; the old plain notification is gone. Reminder.kt BootReceiver also re-sets single alarms. Manifest: new permissions, service, activity, receiver, TTS query.
- MainActivity.kt bridge: setAlarm, listAlarms, cancelAlarm, setAlarmCfg, alarmStatus, openAlarmSetting.
- Ai.kt: tools set_alarm / list_alarms / cancel_alarm + an ALARM rule in the live prompt. index.html: tool handlers, Settings > Alarms (voice: AI voice / Phone voice / Ring only), "Routine and alarms" page lists single alarms, "Alarm permissions" page (exact alarms, battery, lock screen, notifications) with a "ring in 1 minute" test.
Notes: USE_EXACT_ALARM is for alarm/calendar apps in the Play policy - declare it as an alarm-clock use. The alarm volume is raised to ~70 % if lower than 60 % and put back after.
Checked: index.html script syntax; the new Settings rows and pages in Chromium with a fake Android bridge. Not checked: compile, ringing on a phone, the Gemini WAV (assumes 24 kHz mono 16-bit as Ai.tts says), Oppo background kill, DND.
