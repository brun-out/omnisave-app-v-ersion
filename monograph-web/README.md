# OmniSave Monograph Web Viewer

This folder contains the static Firebase Hosting site for OmniSave's public Monograph reader (`https://gen-lang-client-0760665460.web.app/monograph/<slug>`).

## Deploy Once with Firebase CLI

From the project root directory (containing `firebase.json`):

```bash
firebase login
firebase use gen-lang-client-0760665460
firebase deploy --only hosting
```

Once deployed, published Monograph links open directly in any browser (and verify Android App Links via `/.well-known/assetlinks.json`).
