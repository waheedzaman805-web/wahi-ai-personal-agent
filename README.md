# WAHI AI Personal Agent

A lightweight, mobile-friendly Urdu/English personal workspace.

## Included
- Responsive light interface
- English/Urdu language toggle
- Clearly labelled demo chat (not connected to a real AI model)
- Browser voice input where supported
- Local task checklist and quick notes
- PWA manifest and basic offline app-shell caching
- GitHub Actions workflow for GitHub Pages deployment

## Publish
The workflow deploys the site on pushes to `main`. In repository Settings → Pages, select **GitHub Actions** as the source if required.

## Real AI connection
This starter build does not connect to an AI model. Real AI requires a secure server-side backend and an AI provider. Never place private API keys in browser JavaScript or a public repository. No paid API is included.

Tasks and notes use this browser's local storage. Clearing browser data removes them.

## Enable real AI (free-tier dependent)

The `api/chat.js` endpoint is a Vercel serverless function. Deploy this repository to Vercel (Hobby is free for personal projects), then add an environment variable named `GEMINI_API_KEY` in the Vercel project settings. Create the key in Google AI Studio. Do not put the key in GitHub, `app.js`, or any public file.

After the Vercel deployment and environment variable are ready, open the Vercel deployment URL. The chat UI automatically uses `/api/chat` on Vercel; GitHub Pages continues to show the clearly labelled demo until the backend is deployed.

Google Gemini API free-tier access depends on account/project eligibility and quotas. It is not guaranteed to be available for every account, and usage limits can apply. Do not enable billing or add a payment method unless you independently decide to do so.
