# Readly

Read books in the language you're learning. Tap any word to see what it means in that sentence, hear it, and save it to flashcards.

- Library: import PDF, EPUB and TXT books, or add free classics from the built-in store (Project Gutenberg)
- Reader: tap a word for its meaning in context, the sentence translation and pronunciation; themes, fonts, text size, brightness; two-page spread on tablets in landscape
- Cards: saved words with example sentences, daily goal and spaced-repetition review
- 260+ languages; offline language packs on the phone, free Google Translate otherwise
- Home-screen widget with your saved words

## Releasing an update

1. Commit your changes.
2. Tag the version and push the tag. The tag message becomes the "What's new" text in the app:

   ```
   git tag -a v1.0.2 -m "Fixed page turning on tablets"
   git push origin v1.0.2
   ```

3. GitHub Actions builds and signs the APKs and publishes the release. Installed apps see it on their next launch (or Settings → Check for updates) and install it with one tap.

The version code comes from the tag (v1.2.3 → 10203), so every new tag must be higher than the last.

Signing uses the repository secrets `READLY_KEYSTORE_B64`, `READLY_KEYSTORE_PASSWORD`, `READLY_KEY_ALIAS` and `READLY_KEY_PASSWORD`. Keep a backup of the keystore: without it, updates can't be installed over existing copies.
