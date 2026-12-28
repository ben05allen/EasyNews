# Easy News

A personal Android reader for [NHK やさしいことばニュース](https://news.web.nhk/news/easy/). It runs on Android 8.0 or newer. Keep Android System WebView up to date for NHK ONE.

## Reading

Tap a story in **Latest** or **Saved**. Use **A−**, **A+** and **Furigana** to adjust the text. Tap **NHK ↗** to open the original in your browser.

A bookmark keeps a story in **Saved**. **Available offline** means the full text is on your device. The app keeps downloaded text for recent and bookmarked stories. Bookmarks are shared across sources. Clearing app storage removes saved stories, preferences and the in-app NHK session.

## News sources

### Private Tailscale server

This repository includes a small Python service that exposes the subset of the nhk-easy-api format used by the reader. It reads the [NHK Easier RSS feed](https://nhkeasier.com/feed/), a third-party source of NHK articles with furigana. It refreshes every 30 minutes and keeps the last successful feed if the upstream site is unavailable. This option requires neither MySQL nor an NHK ONE session.

The app starts with direct NHK access unless you have saved a server. Tap **Source**, enter the server’s Tailscale IPv4 address and tap **Save**. The app adds HTTPS and port 8081 to a bare Tailscale IPv4 address. You can also enter a full URL such as `https://news.example.com:8081`. The example is a placeholder. Your selection persists in the app’s private preferences across restarts. Tap **Source** to edit it, or **Use NHK directly** and **Save** to remove it. Keep Tailscale connected when refreshing from your private server.

The server needs Linux with a systemd user manager, Python 3.11+, OpenSSL 3 and Tailscale. Run the installer on the same machine used to build the APK. Supply your Android device’s Tailscale IPv4 address.

```sh
server/install.sh PHONE_TAILSCALE_IPV4
./gradlew -PpersonalServer=true assembleDebug
```

The service binds to the host’s Tailscale IPv4 address on TCP 8081 and accepts requests only from that address and the configured phone address. Tailnet rules must also permit the connection. The installer stores the server addresses, key, feed and Android TLS resources in `~/.local/share/easynews/`, outside the checkout.

The standard build contains no personal server settings. The optional `-PpersonalServer=true` debug build trusts the local server’s self-signed certificate for its specific IP address. This personal APK therefore contains the server IP in its TLS configuration and certificate. Keep the APK private. Both builds require manual address entry to select a server.

Run the installer again after server code or address changes. The local certificate lasts two years and the installer renews it within 30 days of expiry. Rebuild and reinstall the APK if the certificate or server address changes. The user service starts with the user manager. For operation while logged out, the host must have user lingering enabled.

```sh
systemctl --user status easynews
journalctl --user -u easynews -n 20
curl --cacert ~/.local/share/easynews/server.crt "https://$(tailscale ip -4):8081/health"
systemctl --user disable --now easynews  # stop and disable automatic startup
```

### Direct from NHK (default)

No server is required. The app requests NHK’s JSON headline feed with your in-app NHK ONE session when available. It falls back to the [public sitemap](https://news.web.nhk/news/easy/sitemap/sitemap.xml) and headline previews.

Tapping an uncached article downloads its HTML with OkHttp. The app parses the article paragraphs and ruby annotations with jsoup. If NHK returns a confirmation page, tap **Open NHK ONE**, review NHK’s terms and make your own choices. Tap **Continue to article** to retry. The in-app session is separate from your phone browser. You may need to repeat setup if the session expires.

### Your own nhk-easy-api server

[nhk-easy-task](https://github.com/nhk-news-web-easy/nhk-easy-task) collects articles into MySQL. [nhk-easy-api](https://github.com/nhk-news-web-easy/nhk-easy-api) serves that database. Both run separately from this app.

1. Tap **Source**, enter your server’s HTTPS base URL or its full `/news` endpoint, then tap **Save**.
2. Refresh to request the last 14 days via `GET /news` with UTC `startDate` and `endDate`. The app caches up to 12 recent articles, including their full text, without opening NHK ONE. It never forwards your NHK session to the API.
3. To switch back, tap **Source**, **Use NHK directly**, then **Save**.

For a server already running on port 8080 on your computer, connect your phone with USB debugging enabled, run `adb reverse tcp:8080 tcp:8080` and enter `http://127.0.0.1:8080`. HTTP is limited to localhost. Use an HTTPS endpoint for a remote server.

Both sources feed a local reader. Its WebView blocks network access and scripts in article content. The app uses JavaScript to show or hide furigana in place, keeping line breaks and scroll position stable. Only the optional NHK ONE setup screen loads a live site inside the app.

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
python3 -m unittest discover -s server
EASY_NEWS_LIVE=1 ./gradlew testDebugUnitTest --rerun-tasks
# After installing the private server
EASY_NEWS_PRIVATE=1 ./gradlew testDebugUnitTest --rerun-tasks
```

The private server test fetches actual articles using the local debug certificate. The other API tests use sample articles and a local mock server. The opt-in live check retrieves the public index and three headline previews. It does not interact with NHK ONE’s confirmation page.
