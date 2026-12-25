# Country Helper for TikTok

An independent Android helper that remembers a country choice and opens TikTok's official sign-up page inside this app.

## How it works

1. Choose a country in the helper.
2. Tap Continue. TikTok's official sign-up page opens inside the app.
3. A large **Change country** button remains above the TikTok page. It lets the user change the helper's remembered country at any time; the selection is saved on the device.
4. For phone sign-up, the user can use the displayed calling code to choose the matching country in TikTok's own phone country-code menu.

## Important distinction

The country shown in TikTok's footer as the account's location/region is determined by TikTok. The helper's country picker cannot change that TikTok-controlled region label or guarantee account region. The large button changes the helper's selected country and its on-screen reminder only; it does not inject scripts into TikTok or alter TikTok's form.

Never enter TikTok passwords or verification codes anywhere except TikTok's official sign-up page.

## Build

```bash
gradle --no-daemon :tiktok-country-helper:assembleDebug
```

APK output:

`tiktok-country-helper/build/outputs/apk/debug/`
