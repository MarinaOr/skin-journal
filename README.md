# Skin Journal

A skincare companion: track morning and evening routines, log weekly check-ins with
progress photos, check your products for ingredient clashes, get tips tuned to your age,
skin, season, climate and progress, and see which cosmetic treatments fit you.

- `web/index.html` is the whole app as one web page (also published as a Claude artifact).
- The rest of the repository is an Android app that wraps that page. It works fully
  offline, needs no internet permission, and keeps all data on the phone.

Skin Journal gives general skincare information, not medical advice.

## What the Android app adds
- Offline: the page and its fonts are bundled in the APK.
- Progress photos from the camera or gallery, stored on the phone only.
- Daily morning and evening routine reminders, and a weekly check-in reminder
  (set them under Profile > Reminders).
- "Share a backup" sends your journal (text, not photos) to any app, such as Drive or email.
- The back gesture moves between sections, then leaves the app.
- Light and dark mode follow the phone's setting.
- No cloud backup of journal data or face photos.

## Install the ready-made APK
Copy `SkinJournal-1.0-debug.apk` to the phone, open it, and allow "install unknown apps"
for the app you opened it from. It is debug-signed: fine for personal use, not for the Play Store.

## Build it yourself
Needs JDK 17+ and the Android SDK (platform 36, build-tools 35), or just Android Studio.

    echo "sdk.dir=/path/to/Android/sdk" > local.properties
    ./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk

## Update the web app inside it
`web/index.html` is the same page as the online version. After changing it:

    ./sync-web.sh                  # copies it into app/src/main/assets, swapping Google Fonts for bundled fonts

## Publishing on Google Play
Create an upload key, add a `signingConfigs.release` block to `app/build.gradle`,
run `./gradlew bundleRelease`, and upload the .aab in Play Console. Health-related
apps need a privacy policy; this app collects nothing off the device.

## Layout
- `app/src/main/java/app/skinjournal/MainActivity.java`: WebView host, photo picker, back handling, JS bridge (`window.SkinApp`)
- `Reminders.java`, `ReminderReceiver.java`: notification scheduling (survives reboots)
- `app/src/main/assets/`: the bundled page and fonts (Fraunces, Figtree; SIL Open Font License)
