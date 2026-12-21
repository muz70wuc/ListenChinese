# ListenChinese

ListenChinese ist eine deutschsprachige Android-App zum Chinesischlernen.
Sie verbindet Hörverständnis, Vokabelverwaltung, Handschrift, Tests und
Ausspracheübungen. Vokabeln, Lernstände und Statistiken werden lokal in einer
Room-Datenbank gespeichert; die App benötigt für diese Funktionen kein eigenes
Backend.

## Screenshots

Die folgenden Originalaufnahmen zeigen die fünf Bereiche der App. Die Bilder
liegen unter [`docs/screenshots/`](docs/screenshots/); eine Zuordnung und der
noch offene Screenshot-Wunsch stehen in der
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
<summary>Testen: 10 ausgewählt, 7 Fragen verfügbar</summary>

![Testansicht mit gewählter Länge 10 und sieben verfügbaren Fragen](docs/screenshots/quiz-ten-selected-seven-available.png)

</details>

<details>
<summary>Sprechen: Satzmodus, Referenz und Aufnahme</summary>

![Aussprachetraining im Satzmodus mit HSK1-Liste](docs/screenshots/pronunciation-sentence-mode-hsk1.png)

</details>

Die Vokabelaufnahme zeigt **7 / 11843 bekannt** und bereits die bereinigte
Tab-Leiste **Alle | Bekannt | Listen**. Ein früher gewünschter Zustand mit
`6 / 11843 bekannt` und einem HSK1-Banner ist in den gelieferten Bildern nicht
enthalten. HSK1 erscheint in den Screenshots als Listenfilter; die App rendert
aktuell kein eigenes HSK1-Banner.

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
- Innerhalb des gerankten Kandidatenpools wird ein Satz zufällig gewählt; der
  zuletzt gezeigte Satz wird nach Möglichkeit übersprungen. Eigene Listen
  können als Auswahlquelle dienen.
- Die Wiedergabe lässt sich erneut starten und auf **1,0×**, **0,75×** oder
  **0,5×** stellen. `TtsManager` verwaltet TTS-Initialisierung, Status,
  Sprechrate, laufende Wiedergabe und Beenden der Android-TTS-Engine.
- Beim Bewerten werden Treffer und Fehler pro Wort fortgeschrieben. Ein
  unbekanntes Wort wird nach dem ersten Üben `LEARNING`; ein lernendes Wort
  wird bei mindestens fünf richtigen Antworten und mindestens 80 % Genauigkeit
  `KNOWN`. Ein Fehler bei einem bekannten Wort stuft es auf `LEARNING` zurück.

### Vokabeln – Status und zentrale Listenverwaltung

Die Vokabelansicht bietet die Tabs **Alle**, **Bekannt** und **Listen**, eine
Suche über Hanzi, Pinyin und Übersetzung sowie den Kopfzähler
„bekannt / Gesamtbestand“. Ein Wort lässt sich antippen, um es auszusprechen;
der Status kann zwischen bekannt und nicht bekannt umgeschaltet werden.

- Die `+`-Aktion eines Wortes zeigt seine Listen und erlaubt, es zu einer Liste
  hinzuzufügen oder daraus zu entfernen.
- Listen können erstellt, umbenannt, dupliziert oder gelöscht werden. Der
  Daten-Layer unterstützt auch das Kopieren und Verschieben von Wörtern
  zwischen Listen.
- Listenmitgliedschaft und Wortstatus sind gekoppelt: Das Hinzufügen markiert
  das Wort als bekannt; wird es aus seiner letzten Liste entfernt, wird es
  wieder unbekannt. Auch das Löschen einer Liste kann daher Wortstatus ändern.
- Die UI zeigt Statusfarben für bekannt und nicht bekannt. `LEARNING` wird in
  dieser Ansicht mit den nicht bekannten Wörtern zusammengefasst.
- Die Suche liefert höchstens 150 Einträge pro Abfrage. Die Listen-Prozentzahl
  wird derzeit aus dieser angezeigten Liste berechnet und kann bei längeren
  Listen oder aktiver Suche unvollständig sein.

Der gelieferte Vokabel-Screenshot dokumentiert den Stand mit **7 / 11843
bekannt**, Suchfeld, Wortkarten, `+`-Aktion und der Tab-Leiste
**Alle | Bekannt | Listen**. HSK1 ist kein eingebauter Katalog-Banner, sondern
ein möglicher Name einer selbst angelegten Liste.

### Schreiben – chinesische Zeichen im Tianzige-Raster

Die Schreibübung zeigt ein Zeichen, Pinyin und Bedeutung in einem
Tianzige-ähnlichen Raster mit Mittellinien und diagonalen Hilfslinien. Die
Vorlage mit dem blass eingeblendeten Zielzeichen ist ein- und ausschaltbar.
Nutzer können Striche löschen, die Zeichnung prüfen und zum nächsten Zeichen
wechseln.

- Ohne Listenfilter stammen die Zeichen aus den als bekannt markierten
  Vokabeln; mit Listenfilter aus den Wörtern der gewählten Liste.
- Zeichen werden aus den Hanzi-Einträgen extrahiert und dedupliziert.
  Ungeübte beziehungsweise bisher schwach bewertete Zeichen werden bevorzugt.
- `character_stats` speichert Versuche, letzten Score, Score-Summe und
  Änderungszeitpunkt.
- **Bewertungsgrenze:** Der aktuelle Evaluator erkennt keine Strichfolge und
  vergleicht nicht die gezeichnete Form mit dem Zielzeichen. Er bewertet
  hauptsächlich Zeichenflächen-Proportionen und Strichanzahl; der
  `targetCharacter`-Parameter fließt nicht in die Bewertung ein.

Der Screenshot zeigt die HSK1-Liste, aktivierte Vorlage, Wortkarte und das
Raster vor der Eingabe.

### Testen – Multiple-Choice-Wiederholung

Ein Test fragt Hanzi ab, zeigt Pinyin und lässt eine Übersetzungsoption
auswählen. Antwortoptionen werden markiert; am Ende erscheint die Anzahl
richtiger Antworten. Vor dem Start lassen sich die Auswahlquelle und die
gewünschte Testlänge einstellen.

- Auswahlquelle ist entweder **Alle Bekannten** oder eine eigene Liste.
- Die Längenauswahl lautet **5**, **10** oder **20 Fragen**. Gibt es weniger
  passende Wörter als gewählt, ist der Test entsprechend kürzer: Der Screenshot
  zeigt 10 als Auswahl, aber tatsächlich sieben verfügbare Fragen (`1 / 7`).
- Aus bis zu 100 zufällig geholten Kandidaten werden Wörter mit höherer
  Fehlerquote bevorzugt. Die Reihenfolge wird anschließend gemischt.
- Falsche und richtige Antworten werden im aktuellen Test gezählt, aber nicht
  als dauerhafte Wortstatistik gespeichert. Ablenker werden aus dem
  Wörterbestand gezogen und sind nicht auf die ausgewählte Liste beschränkt.

### Sprechen – Aussprachetraining (Work in Progress)

Der Aussprachebereich übt entweder einzelne Wörter oder ganze Sätze. Eine
eigene Liste kann als Quelle dienen; standardmäßig werden bekannte Wörter
verwendet. Im Satzmodus lädt die App bis zu 50 n+0-Sätze. Die Ansicht bietet
Aufnehmen/Stoppen, Aufnahme anhören, Prüfen, Referenz und Nächstes.

- Die Aufnahme nutzt `AudioRecord` mit 16-kHz-Mono-PCM und einer einfachen
  Voice-Activity-Detection. Wörter werden maximal acht Sekunden, Sätze maximal
  15 Sekunden aufgenommen; erkannte Stille kann die Aufnahme früher beenden.
- Android `SpeechRecognizer` wird mit `zh-CN` und Offline-Präferenz angefragt.
  Ob Offline-Erkennung verfügbar ist, hängt vom Gerät und dessen Sprachpaketen
  ab.
- `ToneSandhiNormalizer` berechnet derzeit eine positionsbasierte
  Zeichenähnlichkeit; das ist keine Pinyin- oder Ton-Sandhi-Erkennung.
- Der als Tonhöhe/Rhythmus bezeichnete Teil von `PitchContourAnalyzer` bewertet
  momentan grobe Lautstärke-/RMS-Bereiche, keine tatsächliche Tonhöhenkontur.
  Der Gesamtscore kombiniert Text mit 70 % und diesen Audiowert mit 30 %.
- **Bekannter Aufnahmefehler:** Bei automatischem Stop kann die UI weiterhin
  „Aufnahme läuft“ anzeigen. Der Auto-Stop-Pfad gibt den `AudioRecord`-Recorder
  nicht zuverlässig frei; wiederholte Aufnahmen können dadurch beeinträchtigt
  werden.
- `pronunciation_stats` speichert Versuche und Scores pro Zieltext.
  `custom_reference_audio` und Import-/Reset-Methoden im ViewModel sind
  vorbereitet; ein Datei-Auswahl- und Reset-Bedienelement ist im Screen noch
  nicht vorhanden. Ohne eingebundene eigene Referenz wird TTS als Referenz
  verwendet.

Der Screenshot zeigt den Satzmodus mit HSK1-Filter, Aufnahme-/Prüf-/Referenz-
Aktionen und der WAV-Datei-Diagnose. Er dokumentiert UI-Zustand, nicht die
Zuverlässigkeit der experimentellen Auswertung.

## Architektur und Daten

- **Plattform:** Kotlin, Jetpack Compose, Android ViewModels, coroutines und
  Flow; Build mit Android Gradle Plugin 8.13.2 und Kotlin 2.0.21.
- **Persistenz:** Room 2.6.1, Datenbankversion 6, Dateiname `hanzi_hoeren.db`.
  Tabellen umfassen Wörter, Sätze und Satz-Wort-Verknüpfungen, eigene Listen,
  Schreibstatistiken, Aussprachestatistiken und Referenz-Audio-Pfade.
- **Migrationen:** Die Room-Migrationen laufen von Version 1 bis 6. Sie legen
  Listen, Schreib- und Aussprache-Statistiken sowie die
  `custom_reference_audio`-Tabelle an. Statusänderungen aktualisieren außerdem
  den gespeicherten Zähler unbekannter Wörter je Satz.
- **Vorbelegung:** `app/src/main/assets/seed.db` wird beim ersten Öffnen als
  Datenbankgrundlage verwendet. Die Seed-Datei selbst enthält 11.843 Wörter,
  31.163 Sätze und 179.480 Verknüpfungen. In der Rohdatei sind 11.543 Wörter
  `UNKNOWN` und 300 `LEARNING`; die Erstinitialisierung/Migration setzt
  Wortstatus auf `UNKNOWN`, sodass der Rohdatei-Status nicht dem frisch
  migrierten App-Status entsprechen muss.
- **Quellaufbereitung:** [`app/src/build_tools/build_seed_db.py`](app/src/build_tools/build_seed_db.py)
  baut die Room-kompatible Seed-Datenbank aus CC-CEDICT- und
  Tatoeba-Quelldaten. Der Seed und Lernfortschritt bleiben lokal; es gibt keinen
  App-Server.
- **TTS:** `TtsManager` fordert eine vereinfachte chinesische Stimme an,
  meldet Initialisierung und fehlende Sprachdaten und verwaltet Wiedergabe
  sowie Sprechrate. Eine installierte Stimme und Offline-Sprachdienste sind
  Android-Systemvoraussetzungen.

## Setup und Build

Voraussetzungen: Android Studio, Android SDK 35 und JDK 17 oder kompatibel.
Projekt in Android Studio öffnen oder den Gradle-Wrapper verwenden:

```sh
./gradlew compileDebugKotlin
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Das Debug-APK liegt anschließend unter
`app/build/outputs/apk/debug/`. Im Repository sind derzeit keine Dateien unter
`app/src/test`; der Unit-Test-Task hat deshalb keine projektspezifischen Tests.
Optionen des Seed-Builders lassen sich anzeigen mit:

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
