# Store listings

Copy these into Play Console → Grow users → Store presence → Main store listing.

---

## NeverForget (`com.venky.reminder`)

**App name** (max 30): `NeverForget: Reminder & Alarm`

**Short description** (max 80):
`Simple reminders, real alarms, and repeats on the days you choose.`

**Full description** (max 4000):

```
NeverForget makes sure the things that matter don't slip by.

ADD A REMINDER IN SECONDS
• "In 15 minutes", "in 2 hours", or "at 12:30 PM" — pick in a tap
• Or just say it: tap the mic and say "remind me to call mom in 15 minutes"
• Change or delete by voice too: "move gym to 7 am", "delete call mom"

REPEAT THE WAY LIFE REPEATS
• Every few minutes, hours, days, months or years
• Weekly on chosen days — Monday and Wednesday, weekdays, weekends
• Monthly on chosen dates — the 5th and the 20th
• Yearly on chosen dates — birthdays and anniversaries
• Or a list of specific calendar dates
• Optional heads-up before each reminder

ALARMS THAT ACTUALLY WAKE YOU
• Choose a quiet notification or a full-screen alarm for each reminder
• Pick any sound from your phone, with or without vibration
• Snooze for 5, 10 or 15 minutes straight from the notification
• Unanswered alarms ring again, up to three times

RELIABLE
• Survives restarts, time-zone changes and app updates
• Tells you once about anything missed while the phone was off
• Pause and resume reminders any time

BACK UP AND RESTORE
• Back up to your own Google Drive, automatically every day
• Restore everything when you reinstall or switch phones
• Or save a backup file wherever you like

PRIVATE BY DESIGN
• No ads, no tracking, no account needed
• Your reminders stay on your phone and in your own Google Drive

Built for everyone: works with TalkBack, large text and dark mode.
```

**Category**: Productivity  **Tags**: Reminders, To-do list, Alarm clock

---

## NeverForget AI (`com.venky.reminder.ai`)

**App name** (max 30): `NeverForget AI: Voice Reminder`

**Short description** (max 80):
`Say reminders your way. An on-device AI understands — nothing leaves your phone.`

**Full description** (max 4000):

```
Everything in NeverForget, plus an AI that understands how you really talk — running entirely on your phone.

JUST SAY IT
• "The dentist thing, ping me after lunch"
• "I don't need the gym reminder anymore"
• "Actually, call mom on Saturday instead"
NeverForget's built-in voice reader handles clear requests instantly. When a sentence is too loose for it, Google's Gemma model reads it on your phone and shows you what it understood. Nothing is saved until you tap Save.

PRIVATE AI
• The AI runs on your phone — what you say is never sent to a server
• The model (about 2.6 GB) downloads once, on Wi-Fi, and is checked before use
• Remove it any time to free space; the app keeps working without it
• Best on phones with 6 GB of memory or more

EVERYTHING ELSE YOU NEED
• Reminders in minutes or hours, or at an exact time
• Repeats every N minutes/hours/days/months/years, weekly on chosen days, monthly on chosen dates, or yearly on chosen dates
• Notification or full-screen alarm, your choice of sound, snooze 5/10/15
• Survives restarts and tells you about anything missed
• Back up to your own Google Drive and restore on a new phone

No ads. No tracking.
```

**Category**: Productivity

Mention in "What's new" for the first release: `First release.`

---

## Graphics checklist (both apps)

| Asset | Size | How |
|---|---|---|
| App icon | 512 × 512 PNG | `graphics/neverforget-icon-512.png`, `graphics/neverforget-ai-icon-512.png` |
| Feature graphic | 1024 × 500 PNG | `graphics/neverforget-feature-1024x500.png`, `graphics/neverforget-ai-feature-1024x500.png` |

The graphics are drawn by `graphics/make_graphics.py` (writes HTML pages) and rendered with
Edge headless, e.g. `msedge --headless=new --window-size=1024,500 --screenshot=out.png page.html`.
| Phone screenshots | 2–8, 16:9 or 9:16, min 320 px | See `screenshots/` |
