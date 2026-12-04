# Play Console forms — suggested answers

These are suggestions based on what the app does. Read each question in Play Console and check
that the answer still matches the build you upload.

## App content → Data safety

**Does your app collect or share any of the required user data types?** Yes
(the optional Google Drive backup sends data off the phone, which Play counts as "collected"
even though it goes to the user's own Drive and the developer never receives it).

**Is all of the user data collected by your app encrypted in transit?** Yes (HTTPS to Google).

**Do you provide a way for users to request that their data is deleted?** Yes — Disconnect in
the app, then delete hidden app data in Google Drive settings (explained in the privacy policy).

| Data type | Collected | Shared | Optional? | Purpose |
|---|---|---|---|---|
| Personal info → Email address | Yes | No | Optional (only if Drive backup is connected) | Account management |
| App activity → Other user-generated content (reminders) | Yes | No | Optional (only if Drive backup is used) | App functionality (backup) |

Not collected: location, contacts, audio (speech is turned to text by the phone's speech service,
not by this app), photos, files, identifiers, analytics, crash logs.

NeverForget AI: same answers. The model download sends no user data.

## App content → Privacy policy
Paste `https://venkateshguggilla.github.io/neverforget-privacy/` (both apps).
It is served from the public repo `venkateshguggilla/neverforget-privacy` (GitHub Pages, `main`
branch). When `privacy-policy.html` changes here, copy it there as `index.html` and push.

## App content → App access
"All functionality is available without special access."

## App content → Ads
"No, my app does not contain ads."

## App content → Content rating
Category: Utility, Productivity, Communication, or Other. Answer "No" to violence, sexual content,
language, controlled substances, gambling. User interaction: "No" (users can't talk to each other).
Shares location: No. Digital purchases: No.

## App content → Target audience
13 and over (or 18 and over). Not designed for children.

## App content → Sensitive permissions

### Exact alarms (`USE_EXACT_ALARM`)
Choose the core-functionality option for alarm/reminder apps. Explanation:
> NeverForget is a reminders and alarm app. Users set reminders and alarm-style reminders for
> exact times (e.g. "call mom at 6:00 PM", "every Monday at 7:00 AM"). An alarm that fires late
> fails the app's core purpose, so it schedules exact alarms for each reminder the user creates.

Risk: Google sometimes treats "reminder" apps more strictly than "alarm clock" apps. If the
declaration is rejected, the app can switch to `SCHEDULE_EXACT_ALARM`, which the user grants in
Settings (the app would then ask for it on first run).

### Full-screen intent (`USE_FULL_SCREEN_INTENT`)
> Used only for reminders the user sets as "Alarm": they ring full-screen, like an alarm clock,
> so they can be heard and dismissed even when the phone is locked. Notification-style reminders
> never use it.

### Foreground service type: media playback
> While an alarm-style reminder is ringing (up to one minute), a foreground service plays the
> user's chosen alarm sound so it keeps ringing with the screen off. It stops when the user
> taps Snooze or Done, or after one minute.

Play asks for a short video: record an alarm-style reminder ringing on the lock screen, then
tapping Snooze. (Ask Claude to record it from the emulator.)

## Google Cloud after the first upload
1. Play Console → Test and release → App integrity → copy **App signing key certificate SHA-1**
   for each app.
2. Google Cloud → Google Auth Platform → Clients → Create client → Android, once per app, with
   that SHA-1 and the same package name.
3. Google Auth Platform → Audience → **Publish app**.
