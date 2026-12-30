# Easy News

Easy News is an Android reader for [NHK やさしいことばニュース](https://news.web.nhk/news/easy/). It downloads articles directly from the [NHK Easier RSS feed](https://nhkeasier.com/feed/) and saves them on the phone. Open the app to start reading. No account or connection setup is required.

## Getting started

You’ll need Android 8.0 or later. To build the app, open the project in Android Studio with JDK 17 and Android SDK Platform 36 installed. Select your phone and click **Run**.

For a command-line build, set `JAVA_HOME` and `ANDROID_HOME`, then run these commands from the project root with a USB debugging device connected.

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Reading articles

**Latest** shows up to 12 recent stories. The app refreshes when it starts. Tap the refresh icon to check again. If the feed is unavailable, you can keep reading downloaded articles.

Tap a headline to read. Use **A−** and **A+** to change text size and **Furigana** to show or hide readings above kanji without losing your place.

Tap the bookmark icon to keep an article in **Saved** after it leaves **Latest**. Both lists show **Available offline** when the full text is stored on the phone.

## Settings

Tap the gear on **Latest** or **Saved**. Changes to text size and furigana carry over between **Settings** and the article reader.

Turn on **Keep screen on** to read without the screen timing out. It starts off and applies only while an article is open.

Choose **System**, **Light** or **Dark** under **Theme**. By default the app follows your phone’s theme.

## Updating from version 0.4

Install the update over the existing app with the same signing key to retain bookmarks, downloaded text and reading preferences. If you copied private connection files into `app/src/debug/res`, remove the old `raw/easynews_server.crt`, `xml/network_security_config.xml` and `values/news_server.xml` files before building.

If an older bookmark contains only a headline, the app fills in the text when it finds the story in the feed. Headlines that have already left the feed remain in **Saved**.

## Development

Run the local tests and Android lint from the project root.

```sh
./gradlew testDebugUnitTest lintDebug
```

To include the live RSS download test, run `EASY_NEWS_LIVE=1 ./gradlew testDebugUnitTest --rerun`. See [STATUS.md](STATUS.md) for manual checks.

## License

The original Easy News code and documentation are available under the [MIT License](LICENSE). Third-party software retains its own licenses. The MIT License does not cover news articles, images or other content fetched from external sources.
