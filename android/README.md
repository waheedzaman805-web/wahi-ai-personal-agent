# WAHI AI Personal Agent — Android

This is the first native Android foundation for WAHI AI Personal Agent.

## First build
GitHub Actions builds a debug APK when files in this folder change. Open the repository's Actions tab, select **Build WAHI AI Android APK**, and download the artifact named `wahi-ai-personal-agent-debug-apk` after a successful run.

## Current capabilities
- Native Android app shell
- Urdu speech input using Android speech recognition
- Spoken responses using Android TextToSpeech (Urdu voice availability depends on the device)
- Opens installed WhatsApp, YouTube, and Chrome apps
- Opens a Pakistan jobs search in the browser
- Sends general questions to the existing Vercel chat endpoint

## Important limits
- This is an early test build, not a finished autonomous agent.
- Voice recognition is initiated by tapping the microphone; always-listening/background operation is not implemented.
- WhatsApp opens the app; sending messages still requires a user-confirmed workflow.
- AI replies require `GEMINI_API_KEY` to be configured in the Vercel project.
