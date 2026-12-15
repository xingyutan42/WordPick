# WordPick

Offline English vocabulary trainer for CET-4 and CET-6, based on the open-source `Wizard679/word-flash` Android app.

## App identity

- Display name: `WordPick`
- Application ID: `com.wordpick.app`
- Stack: Kotlin, Jetpack Compose, SQLite
- Minimum Android version: Android 7.0 (API 24)

## Build APK with GitHub Actions

Push this repository to GitHub. The workflow at `.github/workflows/build-apk.yml` installs JDK 17, Gradle 8.9, Android SDK 35 and Build Tools 35.0.0, rebuilds the word assets from ECDICT, runs the Android unit tests, builds a signed release APK, and uploads it as the `WordPick-release-apk` artifact. It also supports a manual run from the Actions tab.

The CI signing key is temporary and generated for each run. Keep the generated APK for installation; a later build has a different signing key and cannot update that installed copy in place.

## Vocabulary assets

Run the generator when an ECDICT CSV is available:

```bash
python -I scripts/build_cet_vocab.py --ecdict path/to/ecdict.csv --out app/src/main/assets
```

It writes disjoint `words_cet4.json` and CET-6-only `words_cet6.json`, `banks.json`, and `word_index.json` for resolving English-only imports offline. ECDICT is distributed under the MIT License; see the upstream source at <https://github.com/skywind3000/ECDICT>.

## Local verification

```bash
python scripts/verify.py
```

Android unit tests and APK assembly are run by the GitHub Actions workflow. A local Android build requires JDK 17, Android SDK 35 and Build Tools 35.0.0.

## Project guidance

- Project scope: [brief.md](brief.md)
- Current handoff: [HANDOFF.md](HANDOFF.md)
- Docs index: [docs/INDEX.md](docs/INDEX.md)
