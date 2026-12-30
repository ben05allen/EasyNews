# Easy News

Easy News is an Android reader for [NHK やさしいことばニュース](https://news.web.nhk/news/easy/). Read Japanese news with adjustable text size, toggle furigana without losing your place, and bookmark articles for offline reading.

## Getting started

You’ll need Android 8.0 or later. To build the app, open the project in Android Studio with JDK 17 and Android SDK Platform 36 installed. Select your phone and click **Run**.

For a command-line build, set `JAVA_HOME` and `ANDROID_HOME`, then run these commands from the project root with a USB debugging device connected.

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Reading articles

Open **Latest** and tap a headline. Use **A−** and **A+** to change the text size, or **Furigana** to show or hide readings above the kanji. **NHK ↗** opens the original story in your browser.

Tap the bookmark icon to keep an article in **Saved**. Before going offline, check for **Available offline**. A bookmark can save a headline before the full text has downloaded. The app keeps downloaded text while a story is in **Latest** or **Saved**.

## Settings

Tap the gear next to Refresh on **Latest** or **Saved**. Changes to text size and furigana carry over between **Settings** and the article reader.

Turn on **Keep screen on** in **Settings** to read without the screen timing out. It starts off and applies only while an article is open.

Choose **System**, **Light** or **Dark** under **Theme**. By default the app follows your phone’s theme.

## Choosing a source

The app starts with direct access to NHK. If NHK requests confirmation, tap **Open NHK ONE**, review the terms, then tap **Continue to article**. The app has its own session, separate from your phone’s browser.

For automatic downloads of up to 12 recent articles, choose a server.

- **Personal server** — Follow the [Tailscale setup guide](server/README.md) to run the included Python service. It reads the [NHK Easier RSS feed](https://nhkeasier.com/feed/) and preserves furigana.
- **Existing API** — If you already run [nhk-easy-api](https://github.com/nhk-news-web-easy/nhk-easy-api), enter its HTTPS base URL or full `/news` URL.

Tap **Settings → News source**, enter the server address and tap **Save**. The app remembers your choice on the phone. To switch back, select **Settings → News source → Use NHK directly → Save**.

## Development

See [STATUS.md](STATUS.md) for the current scope and verification notes. Run the Android checks and Python server tests from the project root.

```sh
./gradlew testDebugUnitTest lintDebug
python3 -m unittest discover -s server
```

## License

The original Easy News code and documentation are available under the [MIT License](LICENSE). Third-party software retains its own licenses. The MIT License does not cover news articles, images or other content fetched from external sources.
