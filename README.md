# ListenChinese

ListenChinese is an offline-first Android app for learning Chinese through
listening, vocabulary review, handwriting, quizzes, and pronunciation practice.
The app UI is German-language.

## Features

The bottom navigation contains five learning areas:

1. **Üben (listening practice):** Blind listening with `n+0` (sentences without
   unknown words) and `n+1` (sentences with exactly one unknown word). Sentence
   selection considers word error history, frequency/part of speech for the
   `n+1` target, a practice cooldown, and an optional vocabulary list. Learners
   can reveal the sentence, mark missed words, and set TTS speed to 1.0x, 0.75x,
   or 0.5x.
2. **Vokabeln (vocabulary):** Search by Hanzi, Pinyin, or translation; browse
   **Alle**, **Bekannt**, and **Listen**; track the known/total counter; and
   create, duplicate, rename, and delete lists. The `+` action on a word manages
   its list memberships. List membership and the `KNOWN` word status are linked
   by the repository logic. List progress is currently calculated from the
   displayed search results, which are capped at 150 words, so it can be
   incomplete for larger lists or while searching.
3. **Schreiben (writing):** A Tianzige-style canvas with a toggleable character
   template, clear/check/next controls, and per-character attempt and score
   history. The current score is a rough geometric heuristic (bounding-box
   proportions and stroke count), not Chinese handwriting recognition.
4. **Testen (quiz):** Multiple-choice translation quizzes sourced from all
   known words or one selected list. The current question-count choices are 5,
   10, and 20. Questions prioritize words with higher recorded error rates.
5. **Sprechen (pronunciation):** Word and sentence modes, microphone recording,
   recording playback, a TTS reference, and per-target pronunciation statistics.
   This feature is explicitly work in progress; known limitations are listed
   below.

## Architecture and data

- Kotlin, Jetpack Compose, Android ViewModels, coroutines/Flow, and Room 2.6.1.
- Room database version 6, named `hanzi_hoeren.db`, with migrations 1→2 through
  5→6. A Room-compatible `seed.db` is copied from the app assets on first
  creation. User progress and lists remain local; the app has no backend.
- The checked-in seed currently contains **11,843 words**, **31,163 sentences**,
  and **179,480 sentence-word links**. Its initial word status distribution is
  11,543 `UNKNOWN`, 300 `LEARNING`, and 0 `KNOWN`.
- `TtsManager` wraps Android's `TextToSpeech` API and requests a simplified
  Chinese voice. Voice availability and offline speech recognition depend on
  Android device services and installed language data.
- Source data and the seed builder are under `app/src/build_tools/`.

### Pronunciation work in progress

The current speech score should not be treated as a reliable tone assessment:

- Android `SpeechRecognizer` is asked to prefer offline recognition, but it
  starts a separate recognition session; the recorded WAV is not supplied as
  recognition input.
- Text similarity is positional character matching and does not model Pinyin,
  tones, tone sandhi, or robust sentence alignment.
- The component labelled pitch/rhythm currently scores audio amplitude buckets,
  not a pitch contour.
- Automatic recording stop can leave the UI showing an active recording, and
  recorder cleanup on that path needs improvement.
- Custom-reference database and ViewModel methods exist, but the screen does
  not yet provide a file-selection/reset flow.

## Screenshots

Screenshots from the conversation are not present in the workspace yet. Add
them at the paths below; the screenshot folder's
[capture checklist](docs/screenshots/README.md) records the required states:

- [Vocabulary header: `6 / 11843 bekannt` and HSK1 banner state](docs/screenshots/vocabulary-header-6-of-11843-hsk1.png)
- [Vocabulary tabs: `Alle | Bekannt | Listen`](docs/screenshots/vocabulary-tabs-alle-bekannt-listen.png)

The HSK1 banner screenshot is a requested reference state; the current app only
offers HSK1 as an example list name and does not render a dedicated HSK1 banner.

## Setup and build

Requirements: Android Studio, Android SDK 35, and JDK 17. Open the project in
Android Studio or use the Gradle wrapper:

```sh
./gradlew compileDebugKotlin
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is produced under `app/build/outputs/apk/debug/`. The repository
currently has no `app/src/test` source files, so the unit-test task has no
project-authored test cases to run.

To inspect the seed-builder options:

```sh
python3 app/src/build_tools/build_seed_db.py --help
```

`app/src/build_tools/eng_sentences.tsv` is an expanded raw-data file of about
104 MB and is ignored by Git. GitHub blocks individual files larger than
100 MiB; do not add this expanded file to a commit. The compressed
`eng_sentences.tsv.bz2` source is kept in the repository instead.

## Data sources and licenses

The MIT license in this repository applies to the app code only. It does not
relicense third-party dictionary or sentence data:

- [CC-CEDICT](https://cc-cedict.org/wiki/) is licensed under
  [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
- [Tatoeba's terms of use](https://tatoeba.org/en/terms_of_use) state that text
  sentences use CC BY 2.0 France by default, while individual entries can have
  different licenses. Reusers must preserve required author attribution and
  verify the license of each reused item.

The current seed schema stores sentence text but not contributor attribution.
Before redistributing or reusing the Tatoeba-derived seed, confirm that the
source export and its attribution obligations are satisfied. Do not assume
that the app's MIT license covers the data.

## License

See [LICENSE](LICENSE).
