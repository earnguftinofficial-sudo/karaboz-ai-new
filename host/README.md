# ZARU owner-phone API gateway

This gateway is a private OpenAI-compatible adapter for a local AI engine. It does
not provide an AI model by itself and does not create a public URL.

## Requirements

- Python 3 on the owner phone.
- A local llama.cpp server listening only on 127.0.0.1:8081 and serving
  POST /v1/chat/completions.
- A fresh secret API key stored privately on the phone (never in GitHub or the APK).

## Start

In Termux, set the upstream and key in the shell without publishing them:

    export ZARU_UPSTREAM=http://127.0.0.1:8081
    export ZARU_API_KEY='PASTE_A_NEW_PRIVATE_RANDOM_KEY_HERE'
    python host/server.py

The gateway listens on port 8080. Test locally:

    curl -i http://127.0.0.1:8080/health

A chat request must include:

    Authorization: Bearer YOUR_PRIVATE_KEY
    Content-Type: application/json

and POST to:

    /v1/chat/completions

with an OpenAI-compatible JSON body containing a messages array.

## Privacy and public access

- Keep the AI engine bound to 127.0.0.1; do not expose its port 8081.
- Do not commit API keys, VPN configuration files, or model files.
- This gateway deliberately avoids logging message bodies and authorization headers.
- The Android client must use an HTTPS endpoint before public release.
- A public tunnel provider may see connection metadata. For strict message privacy
  across a public relay, add authenticated end-to-end encryption in the Android
  client and decrypt only on this owner phone; TLS alone does not hide content
  from a tunnel provider that terminates TLS.
- A public APK must not contain one shared owner API key. Issue individual,
  revocable user credentials before inviting other people.
- The owner phone must remain powered, connected, and running both the local AI
  engine and this gateway. Android background restrictions can interrupt service.

This is a server adapter only. It does not install llama.cpp, download a GGUF
model, configure a public tunnel, or guarantee 24/7 availability.
