# Diet

A diet tracker for Android. No account and no server: everything is stored in an SQLite database on the phone. An AI of
your choice reads photos and notes, fills in calories and macros, and scores how healthy each food is.

## Screens

- **Progress**: calories of the day against the goal, the weight against a month ago, macros, sugar and salt, the diary with suggestions of known foods that fit what is left, and charts from one week to all time, which you drag to see older days, with comparisons to a month, six months and a year ago and to the day the goal was set, and the highest and lowest weight.
- **Health**: how healthy the eating habits are over time, which foods pull the score down, and a monthly report by the AI: whether you eat better than in the last six months, what to replace, and which ingredients add up.
- **Track**: photos, a note, or both. A note can also hold body weights, for today or any past date. The scale icon enters a weight without the AI and has all older ones behind its clock.
  - The pig opens a **pork check** for photos or a note. The answer is contains pork, likely pork, no pork found, or halal, and nothing is logged.
- **Food**: every food logged so far, with search, favorites and less favorites, nutrition, health score, and what each harmful ingredient does to your health in the amount you eat.
- **Profile**: BMI, body fat estimate, energy use and daily targets. The menu behind the gear has:
  - **AI Settings**: any OpenAI-compatible endpoint (chat completions or responses), key, model and reasoning effort. No token limit is ever sent.
  - **App Settings**: light mode, dark mode, or the same as the phone.
  - **My Profile** and **My Target**: the values the numbers are based on.
  - **My Data**: export to and import from one JSON file.

## How it works

- The app has its own camera, so one tap takes and attaches a photo. Photos are shrunk to 2048 px, sent once, and deleted as soon as the answer is logged. If reading fails they stay in the draft for another try.
- A food the AI finds is matched to the saved ones by the AI's own pick, then barcode, then name and brand. Values read from a label update the saved food; estimates never do.
- The AI saves what one piece of a food weighs, like one brownie of a box, when a note or a label says it. Every request has the list of known foods with these weights, so later "3 pieces" or a photo is enough.
- Harmful ingredients are explained once, when a food is opened for the first time, and saved with it.
- The numbers in the monthly report (days, amounts, trend) are counted by the app, and the AI writes the text. Below 20 logged days it says that there is not enough for a full report. Ingredients eaten on one or two days of a month are left out. The rules are in `domain/Report.kt` and `ai/FoodReply.kt`.
- In a pork check the AI only reports what it finds, and the app makes the verdict: halal is always safe, and gelatin and the like are likely pork unless another origin is stated. The rules are in `ai/PorkReply.kt` and `ai/Prompts.kt`.
- Diary entries keep the values of the day they were eaten. Editing a food by hand can correct past entries too.
- Health letters run from A (85 to 100) to E (below 40) and ignore calories. The rules the AI follows are in `ai/Prompts.kt`.
- The habit score starts from the average quality of the food, weighted by quantity, and loses up to 30 points for large amounts of unhealthy food and up to 25 for eating it too often. The formula is in `domain/Health.kt`.
- The API key is encrypted with the Android Keystore. Cloud backup is off.
- App updates keep the database, and photos waiting to be read are the only thing in the cache.
- An import is checked as a whole before anything changes, and runs as one transaction. Merging keeps all that is on the phone and adds missing days, weights, foods and settings; a day that already has food is left alone. Overwriting replaces everything. The API key is only exported when asked for. The format is in `data/Backup.kt`.

## Design

White or near-black, soft grays, and few but vivid colors with a fixed meaning: blue is neutral, then green for good, and
yellow, orange and red for increasingly bad. The health letters have their own five colors. Colors, type and shapes are in `ui/Theme.kt`, shared parts in `ui/Components.kt`. The typeface is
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
