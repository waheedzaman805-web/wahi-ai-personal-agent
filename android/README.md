# WAHI AI Personal Agent — Android

Native Android app foundation for the WAHI AI Personal Agent.

## Current app features
- Urdu voice input using Android speech recognition (tap the microphone to start).
- Spoken replies using Android TextToSpeech when an Urdu voice is installed.
- Opens WhatsApp, YouTube, Chrome/browser, camera, and Android settings.
- Opens Pakistan job searches and Google Maps searches.
- Opens the phone dialer with a supplied number; it does not place calls automatically.
- Prepares a WhatsApp message for the user; the user must select the recipient and press Send.
- Opens an SMS composer with a supplied number and message; the user must press Send.
- Answers general questions through the Vercel chat API.

## Build
GitHub Actions builds a debug APK when files in `android/**` change. The workflow is **Build WAHI AI Android APK**. The artifact is named `wahi-ai-personal-agent-debug-apk`.

## Requirements and limitations
- Configure `GEMINI_API_KEY` as an environment variable in the Vercel project for AI answers. Never put the key in the Android app or commit it to GitHub.
- This is an early version. It does not listen continuously or operate while the phone is locked.
- It does not silently send WhatsApp/SMS messages, make calls, or control other apps without the user's confirmation.
- Android permissions, installed apps, device speech recognition, and available Urdu text-to-speech voices affect behavior.
- Login/signup is intentionally deferred.
