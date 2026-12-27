# ListenChinese

ListenChinese ist eine deutschsprachige Android-App zum Chinesischlernen.
Sie verbindet Hörverständnis, Vokabelverwaltung, Handschrift, Tests und
Ausspracheübungen. Vokabeln, Lernstände und Statistiken werden lokal in einer
Room-Datenbank gespeichert; die App benötigt für diese Funktionen kein eigenes
Backend.

## Screenshots

Die folgenden Originalaufnahmen zeigen die fünf Bereiche der App. Die Bilder
liegen unter [`docs/screenshots/`](docs/screenshots/); eine Zuordnung und
Hinweise zu historischen UI-Zuständen stehen in der
[Screenshot-Checkliste](docs/screenshots/README.md).

<details>
<summary>Üben: n+1, Lernstatus und Wiedergabegeschwindigkeit</summary>

![Üben mit n+1, Statusanzeigen und Geschwindigkeitswahl](docs/screenshots/practice-n-plus-one.png)

</details>

<details>
<summary>Vokabeln: Zähler, Suche, Status und Tabs</summary>

![Vokabelansicht mit 7 / 11843 bekannt und Alle | Bekannt | Listen](docs/screenshots/vocabulary-header-7-of-11843-tabs.png)

</details>

<details>
<summary>Schreiben: Tianzige, HSK1-Liste und Zeichenvorlage</summary>

![Schreibübung im Tianzige-Raster mit Vorlage](docs/screenshots/writing-tianzige-hsk1-template.png)

</details>

<details>
<summary>Testen (historischer Stand): 10 ausgewählt, 7 Fragen verfügbar</summary>

![Testansicht mit gewählter Länge 10 und sieben verfügbaren Fragen](docs/screenshots/quiz-ten-selected-seven-available.png)

</details>

<details>
<summary>Sprechen: Satzmodus, Referenz und Aufnahme</summary>

![Aussprachetraining im Satzmodus mit HSK1-Liste](docs/screenshots/pronunciation-sentence-mode-hsk1.png)

</details>

Die Vokabelaufnahme zeigt **7 / 11843 bekannt** und die Tab-Leiste
**Alle | Bekannt | Listen**. HSK1 erscheint als Listenfilter einer selbst
angelegten Liste; ein eigenes HSK1-Banner rendert die App nicht. Der
Test-Screenshot zeigt noch die frühere Preset-Auswahl vor dem Update auf die
`1..N`-Steuerung.

## Die fünf Lernbereiche

### Üben – verständliches Hören in kleinen Schritten

Der Üben-Bereich spielt einen chinesischen Satz zunächst ohne Text ab. Nach dem
Aufdecken werden Hanzi, Pinyin, Übersetzung und die erkannten Wörter angezeigt.
Eine optionale Übersetzung kann vor dem Aufdecken notiert werden. Anschließend
kann jedes Wort markiert werden, das beim Hören nicht verstanden wurde.

- **n+0 (Intensiv):** Der Satz enthält keine Wörter mit Status `UNKNOWN`.
- **n+1 (Erweitern):** Der Satz enthält genau ein unbekanntes Wort; dieses wird
  als neues Zielwort hervorgehoben.
- Die Satzsuche verwendet bis zu 300 gerankte Kandidaten, vermeidet kürzlich
  geübte Sätze (Cooldown: zwei Minuten) und berücksichtigt die Fehlerhistorie
  der enthaltenen Wörter. Für n+1 fließen zusätzlich Wortfrequenz und
  Wortart-Flexibilität in die Priorisierung ein.
- Innerhalb der Top-10-Kandidaten wird ein Satz zufällig gewählt; der zuletzt
  gezeigte Satz wird nach Möglichkeit übersprungen. Eigene Listen können als
  Auswahlquelle dienen.
- Die Wiedergabe lässt sich erneut starten und auf **1,0×**, **0,75×** oder
  **0,5×** stellen. `TtsManager` (`logic/audio/`) verwaltet
  TTS-Initialisierung, Status, Sprechrate, laufende Wiedergabe und Freigabe.
- Beim Bewerten werden Treffer und Fehler pro Wort fortgeschrieben. Ein
  unbekanntes Wort wird nach dem ersten Üben `LEARNING`; ein lernendes Wort
  wird bei mindestens fünf richtigen Antworten und mindestens 80 % Genauigkeit
  `KNOWN`. Ein Fehler bei einem bekannten Wort stuft es auf `LEARNING` zurück.

### Vokabeln – Status und zentrale Listenverwaltung

Die Vokabelansicht bietet die Tabs **Alle**, **Bekannt** und **Listen**, eine
Suche über Hanzi, Pinyin und Übersetzung sowie den Kopfzähler
„bekannt / Gesamtbestand“. Ein Wort lässt sich antippen, um es auszusprechen;
der Status kann umgeschaltet werden.

- Die `+`-Aktion eines Wortes zeigt seine Listen und erlaubt, es zu einer Liste
  hinzuzufügen oder daraus zu entfernen.
- Listen können erstellt, umbenannt, dupliziert oder (mit Bestätigungsdialog)
  gelöscht werden. Über das Überlaufmenü (`Weitere Listenaktionen`) sind
  **Wörter kopieren nach…** (`copyWordsBetweenLists`) und
  **Wörter verschieben nach…** (`moveWordsBetweenLists`) verfügbar; über die
  `+`-Aktion öffnet **Mehrfachauswahl…** einen Checkbox-Dialog für
  `updateWordLists`.
- Das Hinzufügen zu einer Liste markiert ein Wort als `KNOWN`; wird es aus
  seiner letzten Liste entfernt (oder seine letzte Liste gelöscht), fällt es
  auf `UNKNOWN` zurück. Lösch- und Mehrfachauswahldialoge weisen explizit auf
  dieses Verhalten hin. Ein manuelles Umschalten eines einzelnen Wortes auf
  `UNKNOWN` belässt es in der Liste, sodass Listen-Fortschritte unter 100 %
  abbildbar bleiben.
- Die Status-Chips unterscheiden **Bekannt** (`KNOWN`), **Lernend** (`LEARNING`)
  und **Unbekannt** (`UNKNOWN`).
- Suchergebnisse sind auf höchstens 150 Einträge pro Abfrage begrenzt. Die
  **Listen-Statistik** (`bekannt / gesamt`, Prozentbalken) nutzt dagegen exakte
  Room-`COUNT(*)`-Flows (`observeCountForList`, `observeKnownCountForList`) und
  ist unabhängig von Suchfilter und 150er-Limit.

### Schreiben – chinesische Zeichen im Tianzige-Raster

Die Schreibübung zeigt ein Zeichen, Pinyin und Bedeutung in einem
Tianzige-Raster mit Mittellinien und diagonalen Hilfslinien. Die Vorlage mit
dem blass eingeblendeten Zielzeichen ist ein- und ausschaltbar. Nutzer können
Striche löschen, die Zeichnung prüfen und zum nächsten Zeichen wechseln.

- Ohne Listenfilter stammen die Zeichen aus den als `KNOWN` markierten
  Vokabeln; mit Listenfilter aus den Wörtern der gewählten Liste.
- Zeichen werden dedupliziert und initial nach Übungsbedarf sortiert. Während
  einer Sitzung bleibt die Reihenfolge stabil, sodass das Aktualisieren von
  `character_stats` den aktiven Index nicht verspringen lässt.
- Beim Listenwechsel werden gezeichnete Striche auch dann geleert, wenn der
  Index bereits auf `0` steht.
- **Bewertungsgrenze (WIP):** `CharacterEvaluator` (`logic/analysis/`) bewertet
  Bounding-Box-Proportionen (30 %), Strichanzahl (30 %), per Bogenlänge
  resampelten Strichverlauf/Geradlinigkeit (25 %) und Flächenverteilung (15 %).
  Eine echte Strichfolge- oder Formprüfung gegen `targetCharacter` erfordert
  noch Vektor-Referenzdaten (z. B. MakeMeAHanzi), die nicht im APK enthalten
  sind.

### Testen – Multiple-Choice-Wiederholung (`1..N`)

Ein Test fragt Hanzi ab, zeigt Pinyin und lässt aus vier Übersetzungsoptionen
wählen. Antwortoptionen werden farbig markiert; am Ende erscheint die Anzahl
richtiger Antworten.

- Auswahlquelle ist entweder **Alle Bekannten** oder eine eigene Liste
  (jeweils nur Wörter mit Status `KNOWN`).
- Die Fragenanzahl lässt sich flexibel im Bereich **`1..N`** über **Slider**,
  **`−`/`+`-Buttons** oder **`Alle (N)`** einstellen.
- `TestSelector.selectWeighted` wählt fehlergewichtet (`Ranking.weakness`) aus
  dem **vollständigen** Bestand bekannter Wörter ohne früheres 100er-Limit;
  Gleichstände und die Ausgabereihenfolge werden gemischt.
- Distraktoren werden nach Übersetzung dedupliziert (Fallback auf den Pool bei
  Kollisionen). Der Empty-State wird sauber angezeigt, wenn keine bekannten
  Wörter vorhanden sind.
- `TestPracticeViewModel` beobachtet `availableCount` reaktiv und lädt den
  Test automatisch nach, sobald im Hintergrund bekannte Wörter hinzukommen (oder
  leert veraltete Fragen, wenn der Pool auf `0` fällt).
- Testergebnisse werden im aktuellen Durchlauf gezählt, aber nicht als
  dauerhafte Wortstatistik zurückgeschrieben.

### Sprechen – Aussprachetraining (Work in Progress)

Der Aussprachebereich trennt **Wort-Modus** (Einzelwörter, Aufnahme max. 8 s)
und **Satz-Modus** (bis zu 50 `n+0`-Sätze, Aufnahme max. 15 s) mit eigenen
Empty-States und skalierter Schriftgröße für Sätze.

- `AudioRecorderManager` (`logic/audio/`) nimmt 16-kHz-Mono-PCM mit einfacher
  VAD auf, schreibt eine RIFF/WAV-Datei in den Cache und serialisiert alle
  `AudioRecord`-Zustandswechsel über einen Lock. Auch bei automatischem Stop
  (Stille/Timeout) wird der Recorder sicher freigegeben und `_liveLevel` auf
  `0f` zurückgesetzt; `MediaPlayer`-Instanzen werden nach Abschluss, Fehler
  oder Release freigegeben.
- Bei `evaluate()` wird die Aufnahme gestoppt, **bevor** Android
  `SpeechRecognizer` (`zh-CN`, Offline-Präferenz) gestartet wird, damit beide
  nicht um das Mikrofon konkurrieren.
- `ToneSandhiNormalizer` (`logic/analysis/`) berechnet nach Bereinigung von
  Satzzeichen/Symbolen/Leerzeichen eine normalisierte
  **Levenshtein-Zeichenähnlichkeit** (`0..100`).
- `PitchContourAnalyzer` (`logic/analysis/`) bewertet experimentelle
  RMS-Lautstärke-Bereiche (`0..85`). Der Gesamtscore kombiniert Text (70 %) und
  Lautstärke/Energie (30 %) und ist in der UI als experimentell gekennzeichnet.
- `pronunciation_stats` speichert Versuche und Score-Summen. Die Reihenfolge
  der Übungseinträge bleibt während einer Sitzung stabil.
- **Offene WIP-Grenzen:**
  - `SpeechRecognizer` wertet weiterhin live über das Mikrofon aus (nicht die
    bereits aufgezeichnete WAV-Datei); Timeout- und Cancellation-Cleanup sind
    abgesichert (`WORD_TIMEOUT_MS` / `SENTENCE_TIMEOUT_MS`).
  - Keine echte Pinyin-, Ton-Sandhi- oder F0-Tonhöhenerkennung.
- **Eigene Referenz-Audios:** `custom_reference_audio` (Dateinamen per
  SHA-256-Hash, Endung `.audio`) ist über **Import** / **Reset** direkt in der
  Zielkarte verdrahtet. Fehlt eine eigene Datei oder schlägt die Wiedergabe
  fehl, fällt die App automatisch auf TTS zurück.

## Projekt- und Paketstruktur

```text
app/
├── build.gradle.kts                         # Module Build (compileSdk 37, compilerOptions, Deps)
├── schemas/com.example.hanzihoeren.data.AppDatabase/
│   └── 1.json .. 6.json                     # Exportierte Room-Schemas (unverändert)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml              # RECORD_AUDIO, offline-first (kein INTERNET)
    │   ├── assets/seed.db                   # Vorbefüllte Seed-DB (Version 1)
    │   └── java/com/example/hanzihoeren/
    │       ├── MainActivity.kt              # Single-Activity-Host, 5-Tab-NavigationBar
    │       ├── data/                        # AppDatabase, Entities, Converters, 6 DAOs, PracticeRepository
    │       ├── logic/                       # 5 ViewModels, PracticeUiState, TestSelector
    │       │   ├── audio/                   # TtsManager, AudioRecorderManager, SpeechRecognitionEngine
    │       │   └── analysis/                # CharacterEvaluator, PitchContourAnalyzer, ToneSandhiNormalizer
    │       └── ui/                          # 5 Compose-Screens (Practice, Vocabulary, Character, Test, Speech)
    ├── test/java/com/example/hanzihoeren/   # JVM Unit- & Robolectric-Tests
    │   ├── data/                            # DatabaseAndRepositoryRobolectricTest
    │   └── logic/                           # TestSelectorAndRankingTest
    │       └── analysis/                    # CharacterEvaluatorTest, PitchContourAnalyzerTest, ToneSandhiNormalizerTest
    ├── androidTest/java/com/example/hanzihoeren/ui/
    │                                        # Compose UI-/Instrumentation-Tests (ComponentsComposeTest, MainAppNavigationTest)
    └── build_tools/                         # build_seed_db.py + CC-CEDICT/Tatoeba-Rohdaten
.maestro/                                    # 3 Maestro-E2E-Flows
docs/screenshots/                            # 5 Screenshots + Checkliste
```

Der aktive Tab in `MainActivity` wird per `rememberSaveable` über
Konfigurationsänderungen erhalten.

## Architektur, Datenbank & Toolchain

- **Plattform:** Kotlin `2.2.10`, Jetpack Compose (Material 3, Dynamic Color ab
  Android 12), ViewModels, Coroutines `1.11.0` und Flow.
- **Build-Toolchain:** Gradle **`9.6.0`**, Android Gradle Plugin **`9.5.3`**,
  KSP **`2.3.6`**, `compileSdk = 37`, `targetSdk = 35`, `minSdk = 24`,
  JVM-Target **`17`** (migriert auf `kotlin { compilerOptions }`).
  - Empfohlenes Build-JDK: **JDK 21** (z. B. JBR 21). Neuere System-JDKs wie
    JDK 25 können mit einzelnen Tools Probleme bereiten.
  - Eine zentrale `val composeBom`-Instanz in `app/build.gradle.kts` wird für
    die getrennten Classpaths `implementation` und `androidTestImplementation`
    wiederverwendet (es gibt keine `libs.versions.toml`).
- **Persistenz:** Room **`2.8.5`**, Datenbankversion **`6`**, Dateiname
  `hanzi_hoeren.db`, **keine** `fallbackToDestructiveMigration()`.
  Migrationen laufen von `1→2` bis `5→6`; `app/schemas/` enthält alle
  Snapshots.
- **Vorbelegung:** `app/src/main/assets/seed.db` (`user_version = 1`, keine
  `room_master_table`) enthält 11.843 Wörter (`UNKNOWN`: 11.543, `LEARNING`:
  300), 31.163 Sätze und 179.480 `sentence_words`-Verknüpfungen.
  `MIGRATION_1_2` setzt beim ersten Öffnen alle Wortstatus auf `UNKNOWN` und
  berechnet `sentences.unknownCount` neu.
- **Quellaufbereitung:** [`app/src/build_tools/build_seed_db.py`](app/src/build_tools/build_seed_db.py)
  baut die Room-kompatible Seed-Datenbank aus CC-CEDICT- und Tatoeba-Daten.

### Übernommene vs. zurückgestellte Updates

- **Übernommen:** `compileSdk 35 → 37` (SDK 37 lokal vorhanden), Room
  `2.8.5`, Coroutines `1.11.0`, `core-ktx 1.20.0`, `activity-compose 1.13.1`,
  `lifecycle-* 2.11.1`, Robolectric `4.18.1`, `espresso-core 3.7.0`
  (API-37-Fix für `InputManager.getInstance()`), `androidx.test.ext:junit 1.3.0`.
- **Bewusst zurückgestellt:**
  - `compose-bom` bleibt auf `2024.12.01` (kein erzwungener Sprung auf
    `2026.12.00`); `ui-test-junit4` ist bereits auf
    `androidx.compose.ui.test.junit4.v2` migriert.
  - `gradle.properties` behält die AGP-9-Kompatibilitätsflags
    (`android.newDsl=false`, `android.builtInKotlin=false` u. a.); die daraus
    resultierende `BaseAppModuleExtension`-Deprecation-Warnung bleibt bewusst
    bestehen, bis eine gezielte Migration auf die neue AGP-DSL erfolgt.

## Setup, Build & Tests

Voraussetzungen: Android Studio, Android SDK 37 (und Emulator/Gerät für UI- &
E2E-Tests) sowie **JDK 21**.

```sh
export JAVA_HOME="/Pfad/zu/jdk-21"
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew compileDebugKotlin testDebugUnitTest assembleDebug
./gradlew connectedDebugAndroidTest
```

Das Debug-APK liegt unter `app/build/outputs/apk/debug/`.

- **JVM Unit- & Robolectric-Tests (`app/src/test/`):** 5 Testklassen (30 Tests)
  für `ToneSandhiNormalizer`, `PitchContourAnalyzer`, `CharacterEvaluator`
  (inkl. Resampling & Strichverlauf), `TestSelector`/`Ranking` sowie
  Room-Listenstatistiken (>150 Wörter), CRUD, `copy`/`move`/`updateWordLists`
  und Practice-Promotionen.
- **Compose Instrumentation-Tests (`app/src/androidTest/ui/`):** 2 Testklassen
  (6 Tests) für Navigation über alle 5 Tabs, Listen-Lebenszyklus (`+`-Zuweisung,
  Status-Toggle, Duplizieren, Löschen), Schreib-Vorlage, `1..N`-Teststeuerung
  und Wort-/Satz-Modus im Sprechen-Bereich.
- **Maestro E2E-Tests (`.maestro/`):** 3 Flows für App-Start, Tab-Wechsel,
  Listenverwaltung + Test-Start und Sprechen-Modi:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
maestro test .maestro/
```

### Seed-Datenbank neu bauen

```sh
python3 app/src/build_tools/build_seed_db.py --help
```

Die entpackte `app/src/build_tools/eng_sentences.tsv` ist ungefähr 104 MB groß
und wird von Git ignoriert. GitHub blockiert einzelne Dateien über 100 MiB;
diese Rohdatei darf daher nicht hinzugefügt werden. Die komprimierte
`eng_sentences.tsv.bz2`-Quelldatei ist im Repository enthalten.

## Datenquellen und Lizenzen

Die MIT-Lizenz in diesem Repository betrifft den App-Code, nicht die
Drittanbieter-Daten:

- [CC-CEDICT](https://cc-cedict.org/wiki/) steht unter
  [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
- Laut [Tatoeba-Nutzungsbedingungen](https://tatoeba.org/en/terms_of_use)
  stehen Textsätze standardmäßig unter CC BY 2.0 France; einzelne Einträge
  können abweichende Lizenzen haben. Bei Wiederverwendung sind die jeweilige
  Lizenz und die erforderliche Autorennennung zu beachten.

Das aktuelle Seed-Schema speichert Satztext, aber keine Beiträger-
Attributionen. Vor einer Weiterverteilung oder Wiederverwendung der
Tatoeba-abgeleiteten Daten müssen Export und Attributionspflichten geprüft
werden. Die MIT-Lizenz hebt diese Anforderungen nicht auf.

## Lizenz

Siehe [LICENSE](LICENSE).
