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
