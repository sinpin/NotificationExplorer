# My WhatsApp

A Kotlin + Jetpack Compose Android app that:
1. **Live-records** incoming WhatsApp / WhatsApp Business notification
   content (text, sender, timestamp, media) into a local Room database —
   so deleted messages survive.
2. **Imports** WhatsApp's own official chat export files (`.txt`/`.zip`
   from *Chat → More → Export chat*) to bring in full two-sided history,
   including everything sent before you installed this app.

Everything is local — no server, no account, no network calls, no root.

## Features

- Covers both `com.whatsapp` and `com.whatsapp.w4b` (WhatsApp Business).
- Chat list → tap a chat → WhatsApp-style bubble view (their messages on
  the left, yours on the right when we know which is which), grouped and
  named exactly as WhatsApp shows the contact/group.
- Import screen: pick an exported `.txt` or `.zip` (with media), preview
  message count, name the chat, and — for a 1:1 chat — tell it which of
  the two participants is you, so bubbles align correctly.
- Deleted messages tagged "deleted by sender" directly on the original
  (best-effort, see limitations).
- Duplicate-safe on both live capture and re-imports.
- Search bar across every stored message, from any chat.
- Never opens the WhatsApp chat itself — viewing here doesn't trigger
  read receipts / blue ticks, including in groups you haven't opened.
- Boot receiver nudges the listener to reconnect quickly after a restart.

## IMPORTANT — what this can and cannot do

1. **Phone fully powered off ≠ recoverable, for LIVE tracking.** A
   notification listener can only catch what's posted while it's running.
   If the phone is off for an entire send-and-delete cycle, there is
   nothing to catch. Nothing gets around this without root.
2. **For full history (including before you installed this app),
   use Import.** WhatsApp's own Export Chat feature is the only
   non-root way to get a complete transcript. This app reads that file;
   it never touches WhatsApp's encrypted database directly.
   - Use "Include media" when exporting if you want the actual photos/
     videos/voice notes preserved too, not just placeholders.
   - Do this periodically (e.g. every few months) for your parents' chats
     to keep the local archive current — Import is safe to re-run on the
     same file or a newer export; duplicates are skipped automatically.
3. **Deletion detection is best-effort and English-only** — it matches
   WhatsApp's "This message was deleted" notification text. Different
   phone/WhatsApp language won't match (the original message is still
   saved regardless, just without the auto-tag).
4. **Live tracking only ever captures messages you receive**, never ones
   you send (WhatsApp doesn't notify your own device about your own
   outgoing messages). Import is what gives you both sides.
5. **Date/time parsing in imports is best-effort** — WhatsApp's export
   format varies by phone region/language. If a date can't be parsed, the
   app still keeps the message and preserves its position in the
   conversation order using a synthetic timestamp.

## Setup (Android Studio)

1. Unzip and open the folder in Android Studio (Koala/2024.1+).
2. Let Gradle sync. `gradle-wrapper.jar` isn't included (binaries can't be
   generated where this was written) — Android Studio offers to create it
   on first open, or run `gradle wrapper` once if you have Gradle locally.
3. Connect your phone (USB debugging on) and press Run.

## Setup (on your phone)

1. Open the app, tap "Enable now" on the notification-access banner, find
   "My WhatsApp" in system settings, toggle it on.
2. Settings → Apps → My WhatsApp → Battery → Unrestricted, so
   Android doesn't kill the listener.
3. For your parents' existing history: in WhatsApp, open their chat →
   tap their name at the top → More → Export chat → Include media →
   share/save the file → in this app tap "Import a WhatsApp Export chat
   backup" and pick it.
4. Going forward, new messages they send will be captured live too.

## Where the data lives

- Database: `wa_messages.db` (Room/SQLite), app-private storage.
- Media: `files/wa_media/`, app-private storage.
- Uninstalling deletes both — use `adb pull` from
  `/data/data/com.example.notificationexplorer/` for a copy elsewhere, and
  consider backing that folder up somewhere durable given what it holds.

## A note on testing

Written against standard, documented Android APIs (NotificationListenerService,
Room, Jetpack Compose, Navigation-Compose, Coil, java.util.zip) but not
compiled here — no Android SDK/Gradle toolchain in this environment.
Android Studio's first build is the real test; expect at most minor
dependency-version bumps, not a fundamentally broken structure.
