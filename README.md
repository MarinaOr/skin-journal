# Skin Journal

A skincare companion: track morning and evening routines, log weekly check-ins with
progress photos, check your products for ingredient clashes, get tips tuned to your age,
skin, season, climate and progress, and see which cosmetic treatments fit you.

- `docs/` is the whole app as one web page. GitHub Pages serves it at
  https://marinaor.github.io/skin-journal/ (it is also published as a Claude artifact).
- The rest of the repository is an Android app that wraps that page. Each time it opens
  it loads the latest page from the site, keeps a copy for offline use, and keeps all
  journal data and photos on the phone.

## How updates reach the phone
Push a change to `docs/` on `main`. GitHub Pages republishes it within a few minutes,
and the app shows it the next time it is opened (or after an hour in the background).
A new APK is only needed when the Android code itself changes; raise `LATEST_APK` in
`docs/index.html` to the new `versionCode` and older apps show a "Download update" banner.

Skin Journal gives general skincare information, not medical advice.

## What the Android app adds
- Updates itself from the website; works offline from its saved or built-in copy.
- Progress photos from the camera or gallery, stored on the phone only.
- Daily morning and evening routine reminders, and a weekly check-in reminder
  (set them under Profile > Reminders).
- "Share a backup" sends your journal (text, not photos) to any app, such as Drive or email.
- The back gesture moves between sections, then leaves the app.
- Light and dark mode follow the phone's setting.
- No cloud backup of journal data or face photos.

## Install the ready-made APK
Download https://github.com/MarinaOr/skin-journal/raw/apk/SkinJournal.apk on the phone,
open it, and allow "install unknown apps" for the app you opened it from. It is debug-signed: fine for personal use, not for the Play Store.

## Build it yourself
Needs JDK 17+ and the Android SDK (platform 36, build-tools 35), or just Android Studio.

    echo "sdk.dir=/path/to/Android/sdk" > local.properties
    ./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk

## The built-in offline copy
The build packs `docs/` into the APK as its first-run and offline fallback
(`sourceSets.main.assets.srcDirs` in `app/build.gradle`), so there is nothing to sync.

## Publishing on Google Play
Create an upload key, add a `signingConfigs.release` block to `app/build.gradle`,
run `./gradlew bundleRelease`, and upload the .aab in Play Console. Health-related
apps need a privacy policy; this app collects nothing off the device.

## Layout
- `docs/index.html`, `docs/fonts/`: the web app (Fraunces and Figtree fonts, SIL Open Font License)
- `app/src/main/java/app/skinjournal/MainActivity.java`: WebView host, photo picker, back handling, JS bridge (`window.SkinApp`)
- `SiteCache.java`: loads the page from the website first, then the saved copy, then the built-in one
- `Reminders.java`, `ReminderReceiver.java`: notification scheduling (survives reboots)
