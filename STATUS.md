# Easy News status

**Version 0.6 · 30 December 2026**

The phone reads the NHK Easier RSS feed directly. Each refresh merges the full feed with earlier downloads by URL. **Latest** includes today and the previous 89 calendar days in Tokyo. **Saved** retains bookmarked stories regardless of age. Each story uses its original NHK URL as a stable identifier so older bookmarks still match. The reader displays local text and furigana with network loading disabled.

## Verification notes

- Update an existing installation and check that saved articles, text size, theme and furigana preferences carry over.
- Scroll past the first 12 stories. Tap **Latest** to return to the top, then pull down to refresh. New headlines should appear at the top without duplicating old ones.
- Pull down on **Saved** and check that it does not refresh the feed.
- Refresh **Latest**, bookmark a story, disconnect and reopen the app. Check that the saved story opens offline and a failed refresh leaves the list intact.
- Open a long article and toggle furigana midway through and near the end. Check that the same line stays in view.
- Enable **Keep screen on** in **Settings**, open an article and wait past the phone’s screen timeout. Return to **Latest** and check that the screen sleeps normally.
