# Easy News

Easy News is an Android reader for [NHK やさしいことばニュース](https://news.web.nhk/news/easy/). It downloads articles directly from the [NHK Easier RSS feed](https://nhkeasier.com/feed/) and saves them on the phone. Open the app to start reading. No account or connection setup is required.

## Install on Android

[**Download Easy News v0.6 for Android**](https://github.com/ben05allen/EasyNews/releases/download/v0.6/EasyNews-v0.6.apk) · [Release notes](https://github.com/ben05allen/EasyNews/releases/tag/v0.6)

You’ll need **Android 8.0 or later** and an internet connection for your first download. Installing an app from a file outside Google Play is called *sideloading*.

1. On your phone, tap the download link above. If you’re on the GitHub release page, expand **Assets** and choose **EasyNews-v0.6.apk**. The ZIP and TAR files are for developers.
2. Open the APK from the download notification or **Files → Downloads**. Only open a file you trust from this project.
3. If Android asks for permission, tap **Settings** and switch on **Allow from this source** for the browser or file manager you just used. Go back and tap the APK again if needed.
4. Check that the installer says **Easy News**, then tap **Install → Open**. Leave Google Play Protect on and let it scan the app if prompted.
5. If you enabled permission in step 3, search your phone’s Settings for **Install unknown apps**. Select the same browser or file manager and turn **Allow from this source** off again.

If your phone blocks the installation, keep its security settings in place. Menu names vary by phone. See [Google’s installation guide](https://support.google.com/pixelphone/answer/7391672?hl=en-GB) for help.

**First read** — Open **Latest**, tap a headline and try the **Furigana** switch to see the readings above the kanji.

## Reading articles

Pull down at the top of **Latest** and release to refresh. Scroll down for older articles. Tap the active tab to return to the top.

The app also refreshes when it starts. **Latest** keeps the stories your phone downloads from the last 90 days, grouped by publication date in Japan. Your history grows as you refresh. The first download contains only the stories still in the RSS feed. You can read downloaded articles offline.

Tap a headline to read. Use **A−** and **A+** to change text size and **Furigana** to show or hide readings above kanji without losing your place.

Tap the bookmark icon to keep an article in **Saved** until you remove the bookmark, even after it leaves **Latest**. Both lists show **Available offline** when the full text is stored on the phone.

## Settings

Tap the gear on **Latest** or **Saved**. Changes to text size and furigana carry over between **Settings** and the article reader.

Turn on **Keep screen on** to read without the screen timing out. It starts off and applies only while an article is open.

Choose **System**, **Light** or **Dark** under **Theme**. By default the app follows your phone’s theme.

## Updating

For future updates, download the APK from the [latest GitHub release](https://github.com/ben05allen/EasyNews/releases/latest) and tap **Update**. Keep the existing release installed to retain your bookmarks and settings.

**Switching from an Android Studio debug build?** The GitHub release uses a different [signing key](https://developer.android.com/studio/publish/app-signing#considerations). Uninstall the debug build once before installing the release. This clears bookmarks, downloaded articles and preferences. First-time users can skip this step.

If you update from version 0.4 using the same signing key, older bookmarks that contain only a headline can still pick up the full text while the story remains in the feed.

## Development

To build the app, open the project in Android Studio with JDK 17 and Android SDK Platform 36 installed. Select your phone and click **Run**.

For a command-line build, set `JAVA_HOME` and `ANDROID_HOME`, then run these commands from the project root with a USB debugging device connected.

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

If you copied private connection files into `app/src/debug/res` for version 0.4, remove the old `raw/easynews_server.crt`, `xml/network_security_config.xml` and `values/news_server.xml` files before building.

Run the local tests and Android lint from the project root.

```sh
./gradlew testDebugUnitTest lintDebug
```

To include the live RSS download test, run `EASY_NEWS_LIVE=1 ./gradlew testDebugUnitTest --rerun`. See [STATUS.md](STATUS.md) for manual checks.

## License

The original Easy News code and documentation are available under the [MIT License](LICENSE). Third-party software retains its own licenses. The MIT License does not cover news articles, images or other content fetched from external sources.
