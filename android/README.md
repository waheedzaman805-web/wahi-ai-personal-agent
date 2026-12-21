# WAHI AI Personal Agent — Android

Native Android application foundation. Login/signup is intentionally deferred.

## Included in version 1.2
- Urdu-first voice input with Android speech recognition; tap the microphone for each command.
- Optional microphone foreground service for continued speech recognition while the screen is off. It displays a persistent Android notification; tap the notification to return to the app. Start it only while the app is visible, and stop it with the app button or notification action.
- Spoken replies using Android TextToSpeech when an Urdu voice is installed.
- Opens WhatsApp, YouTube, Chrome/browser, Gmail, Facebook, Instagram, camera, Settings, Messages, and phone dialer when installed/available.
- Searches Pakistan jobs and Google Maps.
- Prepares WhatsApp messages; when a phone number is provided, opens a WhatsApp chat link with the message filled in. The user must review and press Send.
- Opens the SMS composer; the user must review and press Send.
- Answers general questions through the Vercel API and keeps recent conversation context while the app remains open.

## Build
GitHub Actions builds a debug APK when files in `android/**` change. Workflow: **Build WAHI AI Android APK**. Artifact: `wahi-ai-personal-agent-debug-apk`.

## Required setup
Add `GEMINI_API_KEY` as an environment variable in the Vercel project. Create it in Google AI Studio and enter it directly in Vercel; never share it in chat or commit it to GitHub.

## Important limitations
- This is the first usable foundation, not yet a full autonomous/always-on assistant.
- Background voice mode is user-started and visibly indicated by an ongoing notification. It is not a hidden hotword detector; Android may restrict microphone use, speech recognition availability, or service lifetime depending on OS version and device power settings.
- Background recognition does not silently execute commands. Return to the app to review and submit recognized text. Android restricts launching other apps from the background.
- Android does not allow silent unrestricted control of other apps. Calls, SMS and WhatsApp messages require user review/confirmation.
- Urdu speech recognition and Urdu text-to-speech depend on services/voices available on the phone.
- AI chat requires internet and a valid provider key; quotas and provider availability may apply.
- No login/signup is included by design.
