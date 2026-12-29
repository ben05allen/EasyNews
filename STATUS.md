# Easy News status

**Version 0.4 · 29 December 2026**

The reader covers the current personal reading workflow. No new features are planned.

## Working today

- Browse recent headlines, adjust text size and toggle furigana without losing your place.
- Bookmark stories and read downloaded articles offline.
- Choose direct NHK access or a compatible server. The [private Tailscale service](server/README.md) has served articles to an Android phone over HTTPS.

## Verification notes

The automated checks cover headline parsing, article extraction and the API client. The direct NHK ONE confirmation flow still needs an end-to-end check on a phone.

When changing the reader, open a long article and toggle furigana midway through and near the end. Check that the same line stays in view. For offline changes, bookmark a downloaded article, disconnect and reopen it from **Saved**.
