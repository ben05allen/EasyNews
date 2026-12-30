# Easy News status

**Version 0.4 · 30 December 2026**

The settings gear is available on both **Latest** and **Saved**.

## Working today

- Browse recent headlines, adjust text size, keep the screen on while reading and toggle furigana without losing your place.
- Choose a system, light or dark theme for the app and article text.
- Bookmark stories and read downloaded articles offline.
- Choose direct NHK access or a compatible server. The [private Tailscale service](server/README.md) has served articles to an Android phone over HTTPS.

## Verification notes

The automated checks cover headline parsing, article extraction and the API client. The direct NHK ONE confirmation flow still needs an end-to-end check on a phone.

When changing the reader, open a long article and toggle furigana midway through and near the end. Check that the same line stays in view. For offline changes, bookmark a downloaded article, disconnect and reopen it from **Saved**.

To check **Keep screen on**, enable it in **Settings**, open an article and wait past the phone’s screen timeout. The screen should stay on. Return to **Latest** and check that the screen sleeps normally. Reopen **Settings** and check that the switch is still on.
