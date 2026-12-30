# Diet

A diet tracker for Android. No account and no server: everything is stored in an SQLite database on the phone. An AI of
your choice reads photos and notes, fills in calories and macros, and scores how healthy each food is.

## Screens

- **Progress**: calories, macros, sugar and salt of the day against the targets, the diary, and charts from one week to all time with comparisons to a month, six months and a year ago. The buttons at the bottom log a weight, add food, and suggest known foods that fit what is left of the day.
- **Food**: every food logged so far, with search, favorites and less favorites, nutrition, ingredients and health score.
- **Health**: how healthy the eating habits are over time, which foods pull the score down, and replacements suggested by the AI.
- **Profile**: BMI, body fat estimate and energy use, plus the daily targets.
- **AI settings**, behind the gear in Profile: any OpenAI-compatible endpoint (chat completions or responses), key, model and reasoning effort. No token limit is ever sent.

## How it works

- Photos are shrunk to 2048 px, sent once, and deleted as soon as the answer is logged. If reading fails they stay in the draft for another try.
- A food the AI finds is matched to the saved ones by the AI's own pick, then barcode, then name and brand. Values read from a label update the saved food; estimates never do.
- Diary entries keep the values of the day they were eaten. Editing a food by hand can correct past entries too.
- Health letters run from A (85 to 100) to E (below 40) and ignore calories. The rules the AI follows are in `ai/Prompts.kt`.
- The habit score starts from the average quality of the food, weighted by quantity, and loses up to 30 points for large amounts of unhealthy food and up to 25 for eating it too often. The formula is in `domain/Health.kt`.
- The API key is encrypted with the Android Keystore. Cloud backup is off.

## Design

White or near-black, soft grays, and one blue for progress. The only other colors are the pale health letters, which also
mean better and worse. Colors, type and shapes are in `ui/Theme.kt`, shared parts in `ui/Components.kt`. The typeface is
[Geist](https://github.com/vercel/geist-font), under the license in `GEIST-LICENSE.txt`.

## Build

Needs JDK 17 or newer and the Android SDK (platform 37.1). Put `sdk.dir=/path/to/sdk` in `local.properties`.

    ./gradlew testDebugUnitTest     # unit tests
    ./gradlew assembleDebug         # installs next to the release as a separate app
    ./gradlew assembleRelease       # app/build/outputs/apk/release

The release is signed with `signing/release.p12` and `signing/release.properties` (`alias=` and `password=`), which are
not in git. Without them the release build is signed with the debug key. Keep a copy of both files: Android only
installs an update that is signed with the same key.

All work goes straight to `main`. To release, raise `versionCode` and `versionName` in `app/build.gradle.kts`, tag the
commit `v<versionName>`, and attach the APK to a GitHub release.
