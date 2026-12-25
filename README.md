# Karaboz AI for Android

Karaboz AI is an Urdu-first native Android client for the Karaboz API running on the same Android phone in Termux.

## Automatic local connection

The app defaults to `http://localhost:8000`. This is the local Termux `app_server.py` proxy. That proxy serves the web UI and forwards chat requests to the authenticated API on port 8080 using the API key stored privately in Termux. Therefore the APK does not contain or need the API key, and no public Cloudflare URL is needed when the app and Termux are on the same phone.

Keep these Termux services running:
- `app_server.py` on port 8000
- Karaboz API on port 8080
- the configured local AI engine/upstream (for example Qwen on port 8081)

The app uses `GET /` on the local proxy for a connection check and `POST /v1/chat/completions` for chat. Settings also accepts an external HTTPS API endpoint; an API key is required only for that direct external connection.

## Features

- Urdu-first native chat UI.
- Local Termux proxy configured by default.
- No API key embedded in the APK or committed to GitHub.
- Complete-answer system guidance and local conversation history.
- Cleartext networking is allowed only for localhost; external endpoints must use HTTPS.

## Separate country helper app

This repository also contains an independent Android app module at `tiktok-country-helper/`. It provides a searchable country/region picker, saves the chosen country on the device, and opens TikTok's official sign-up page.

**Important:** TikTok controls its own account registration. The helper cannot force TikTok to use the country selected inside the helper; that selection stays on this device and is not sent to TikTok. It never collects TikTok passwords or verification codes. The user must confirm the country on TikTok's official page.

Build it with:

```bash
gradle --no-daemon :tiktok-country-helper:assembleDebug
```

## Build

GitHub Actions builds both debug APKs on every push to `main`. Look under the workflow run's Artifacts for `karaboz-ai-apk` and `tiktok-country-helper-apk`.
