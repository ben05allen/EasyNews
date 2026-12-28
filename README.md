# Easy News

A personal Android reader for [NHK やさしいことばニュース](https://news.web.nhk/news/easy/). It runs on Android 8.0 or newer. Keep Android System WebView up to date for NHK ONE.

## Reading

- **Latest** shows up to 12 recent headlines grouped by the date in NHK’s sitemap. Tap the refresh icon to check for new stories.
- Tap a headline to open the official page inside the app. NHK may ask you to review its terms and choose how you use the service. Make those choices yourself. The in-app WebView has a separate session from your phone’s browser.
- When the full article is available, the app switches to a reading view. Use **A−**, **A+**, and **Furigana** to adjust the text. Tap **NHK** to see the original page.
- A bookmark adds the headline to **Saved**. Open a story online until the reader appears to keep the text offline. **Available offline** indicates a cached copy. Articles outside both Latest and Saved are removed from the cache during a refresh.
- If NHK changes its page layout, the original page remains available. **Browser** opens the article in your default browser.

The app reads NHK’s [public sitemap](https://news.web.nhk/news/easy/sitemap/sitemap.xml) and article metadata. It recognizes article paragraphs inside `#js-article-body` or `.article-body`. Only the text, paragraph breaks and ruby annotations are retained for offline reading. Bookmarks, reading preferences and cached text live in app storage. Clearing app storage removes them and the in-app web session.

## Build and install

Use JDK 17 and the Android SDK with platform 36. Open this folder in Android Studio or set `JAVA_HOME` and `ANDROID_HOME` before running the commands below.

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

You can also copy the debug APK to your phone and open it there.

## Check

```sh
./gradlew testDebugUnitTest lintDebug
EASY_NEWS_LIVE=1 ./gradlew testDebugUnitTest --rerun-tasks
```

The opt-in live check retrieves the public index and three headline previews. It does not interact with NHK ONE’s confirmation page.
