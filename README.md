# Readly

Read books in the language you're learning. Tap any word to see what it means in that sentence, hear it, and save it to flashcards.

- Library: import PDF, EPUB and TXT books, or add free classics from the built-in store (Project Gutenberg)
- Reader: tap a word for its meaning in context, the sentence translation and pronunciation; themes, fonts, text size, brightness; two-page spread on tablets in landscape
- Cards: saved words with example sentences, daily goal and spaced-repetition review
- 260+ languages; offline language packs on the phone, free Google Translate otherwise
- Home-screen widget with your saved words

## Releasing an update

1. Make your changes.
2. Raise the number in `version.txt` (for example `1.0.0` → `1.0.1`) and write what changed in `release-notes.md`. That text is shown in the app as "What's new".
3. Commit and push to `main`.

GitHub Actions builds and signs the APKs and publishes the release. Installed apps see it on their next launch (or Settings → Check for updates) and install it with one tap. You can also run the "Release" workflow by hand from the Actions tab.

The version code comes from `version.txt` (1.2.3 → 10203), so every new version must be higher than the last.

Signing uses the repository secrets `READLY_KEYSTORE_B64`, `READLY_KEYSTORE_PASSWORD`, `READLY_KEY_ALIAS` and `READLY_KEY_PASSWORD`. Keep a backup of the keystore: without it, updates can't be installed over existing copies.
