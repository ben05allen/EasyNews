# Private Easy News server

The optional Python service reads the [NHK Easier RSS feed](https://nhkeasier.com/feed/) every 30 minutes and keeps the last successful download if a refresh fails. It provides the part of the [nhk-easy-api](https://github.com/nhk-news-web-easy/nhk-easy-api) interface used by [Easy News](../README.md). It runs without MySQL or an NHK ONE session.

## 1. Install on the server

Use a Linux host with a systemd user manager, Python 3.11 or later, OpenSSL 3 and Tailscale. Connect the phone and server to the same tailnet.

Run the installer as your regular user from the repository root. **Supply the phone’s Tailscale IPv4 address.** The installer discovers the server’s address automatically.

```sh
read -r -p "Phone Tailscale IPv4 address: " phone
server/install.sh "$phone"
```

The service listens on the server’s Tailscale IPv4 address on TCP port 8081. It accepts requests from that address and the configured phone. The installer stores the addresses, TLS keys, Android trust settings and feed cache in `~/.local/share/easynews/` outside the checkout.

The service starts with the systemd user manager. Enable user lingering if the service needs to run while you’re logged out.

## 2. Build the Android app

The server uses a self-signed HTTPS certificate. The debug build needs the server’s public certificate and a trust rule scoped to its IP address. Choose the instructions for your build machine.

### Building on the server

```sh
./gradlew -PpersonalServer=true assembleDebug
```

### Building on another computer

Copy the contents of `~/.local/share/easynews/android-res/` from the server to `app/src/debug/res/` on the build computer. Check that both files are in place.

```text
app/src/debug/res/
├── raw/easynews_server.crt
└── xml/network_security_config.xml
```

Git ignores both files. Keep `server.key` on the server. Build the debug app in Android Studio or run `./gradlew assembleDebug`. Use the same signing key as the installed app to update it in place.

The personal APK contains the server IP in its certificate and trust settings. Keep it private. A standard build without those resources cannot verify this self-signed certificate.

## 3. Connect the phone

Install the debug APK. With Tailscale connected, tap **Settings → News source**, enter the **server’s** Tailscale IPv4 address and tap **Save**. The app adds HTTPS and port 8081 to a bare Tailscale IPv4 address. You can also enter a full HTTPS URL.

The app requests the last 14 days using `GET /news` with UTC `startDate` and `endDate` parameters. It caches up to 12 recent articles on the phone. The app keeps NHK session cookies separate from API requests.

## Troubleshooting

Run these checks on the server.

```sh
systemctl --user status easynews
journalctl --user -u easynews -n 20
curl --cacert ~/.local/share/easynews/server.crt "https://$(tailscale ip -4):8081/health"
```

The health check tests local access. To verify the phone’s connection, run `journalctl --user -u easynews -f`, tap **Retry** or refresh the feed, then look for a request from the phone to `/news` with status 200.

- **No incoming request** — Check Tailscale connectivity, tailnet access rules and the host firewall. A successful ping alone does not establish that TCP port 8081 is reachable.
- **Connection rejected** — Check that the phone’s current Tailscale IPv4 address matches the address supplied to the installer.
- **HTTPS verification failed** — Check that the app uses the server IP and that the installed build includes the current trust settings and certificate.

### A host firewall that drops incoming connections

On a host with an nftables `inet filter input` chain and a default drop policy, the following rule allows the configured phone to reach Easy News over Tailscale. Check for earlier drop rules before adding it. Run it once on the server.

```sh
. "$HOME/.local/share/easynews/server.env"
rule="add rule inet filter input iifname \"tailscale0\" ip saddr $PHONE_IP ip daddr $SERVER_IP tcp dport 8081 accept"
sudo /usr/sbin/nft "$rule"
```

This changes the live rules only. After verifying access from the phone, save the rule in the host’s persistent firewall configuration. Keep personal addresses out of Git.

## Maintenance

Rerun the installer after changing server code or Tailscale addresses. The certificate lasts two years. The installer renews it when it has less than 30 days left. If the certificate or server address changes, update the Android trust files and rebuild the app.

To stop the service and disable automatic startup, run `systemctl --user disable --now easynews`.

## Integration tests

The [standard checks](../README.md#development) use local fixtures. The two additional checks below use live data. The first fetches the public NHK index and three previews. The second runs on the configured server and requests articles over HTTPS with its local certificate.

```sh
EASY_NEWS_LIVE=1 ./gradlew testDebugUnitTest --rerun-tasks
EASY_NEWS_PRIVATE=1 ./gradlew testDebugUnitTest --rerun-tasks
```

For local testing of a separate API on your development computer, connect the phone with USB debugging enabled, run `adb reverse tcp:8080 tcp:8080` and enter `http://127.0.0.1:8080` in **Settings → News source**. The app permits plain HTTP only on loopback addresses.
