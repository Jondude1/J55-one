# J55 One

A Plaud-style recorder for J55 earbuds on Android 12 and newer.

Tap the earbud to record. The phone writes a full transcript with speaker labels on its own, with no cloud
and no time limit. J55 One then hands the transcript to the Muse app with instructions for the summary you
picked. You send it in Muse, share Muse's answer back to J55 One, and it files the summary, key points,
action items and mind map on the right recording.

## What it does

- **Earbud controls:** single tap starts and stops, double tap marks a moment, left double tap pauses. Each
  one can be changed, and Touch controls has a tap test.
- **Ready when the earbuds connect:** a notification offers to get ready, and there's a quick settings tile.
- **Sounds and spoken confirmations** in your ear, so you know it heard the tap.
- **Phone mic fallback** if the earbuds' mic isn't available.
- **Start and stop times** on every recording, in the app, the notes and what goes to Muse.
- **Full transcripts on the phone:** Whisper base.en, voice activity detection and speaker matching run on
  the phone with sherpa-onnx. The model files (about 250 MB) download once, the first time.
- **Summary templates:** smart summary, meetings, 1:1s, support calls, lectures, interviews, idea dump,
  voice journal, D&D recaps, talks and sermons, youth lessons, plus your own.
- **Muse handoff:** one message, or parts for very long recordings. Muse's answer comes back by Share or by
  copying it and tapping Paste Muse's answer.
- **Ask across recordings:** finds the passages on the phone and hands them to Muse with your question.
- **Save to a folder** as Markdown with front matter, such as an Obsidian vault.
- **Read aloud** in your ear, **add action items to your calendar**, share as Markdown, text, subtitles or audio.
- **Updates itself** from this repo's latest release.

## Install

1. Open the latest release on this page and download the APK on your phone.
2. Open it and allow installs from your browser when Android asks.
3. In J55 One, allow the microphone, nearby devices and notifications.
4. After that, J55 One shows an "Update available" card whenever there's a new version.

## How it's built

Every push to `main` runs the tests, builds a signed APK and publishes it as a GitHub Release. Other branches
run the unit tests, render every screen to the `screenshots` branch, run lint and build the APK.
