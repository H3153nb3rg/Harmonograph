# Harmonograph für Android: Konzept

Stand: 11.12.2026 · Status: abgestimmt am 11.12.2026, noch kein Code

Dieses Dokument beschreibt eine Android-App auf Basis des bestehenden Processing-Sketches (`Harmonograph/`). Der App-Code kommt als Unterordner `android/` in dieses Repo, damit Rechenkern, Presets und Paletten geteilt werden.

---

## 1. Ziel in einem Satz

Die Android-App ist **reine Visualisierung**: Sie zeigt Harmonograph-Zeichnungen bewegt im Vollbild, vor allem als **Bildschirmschoner und Bilderrahmen**, auch auf alten Telefonen und Tablets. Erstellt, bearbeitet und für den Druck exportiert wird weiterhin nur in der Desktop-App.

## 2. Aufgabenteilung

| | Desktop (Processing) | Android |
|---|---|---|
| Maschinen bauen, Parameter, Zufall | ✓ | – |
| Paletten anlegen | ✓ | nur auswählen |
| Druck-Export PNG 16 Bit / SVG, Video | ✓ | – |
| Favoriten markieren | ✓ Herz-Schalter | ✓ Wischen nach oben |
| Bewegte Darstellung, Bildschirmschoner, Bilderrahmen | – | ✓ |
| Favoriten-Sync Desktop ↔ App | später über Cloud | später über Cloud |

## 3. Modi

Im Vordergrund steht die animierte Visualisierung. Es gibt einen Bildschirm in zwei Betriebsarten:

| | Autopilot (Standard) | Betrachten |
|---|---|---|
| Zweck | Zeichnungen laufen von selbst: Bildschirmschoner, Bilderrahmen | von Hand durchblättern |
| Bewegung | langsames Entstehen, Zoom, Drehung, Farbfluss, Morphing | zeichnet einmal, dann Ansicht per Gesten |
| Gesten | dieselben wie beim Betrachten; der Autopilot pausiert kurz und übernimmt dann wieder | Wischen = anderes Modell, Tippen = Palette, 2 Finger = Zoom/Drehung |
| Einstieg | App-Symbol, Systemeinstellung *Bildschirmschoner* | Menü (langes Drücken) |

Die App startet direkt im Autopiloten. Ein Startbildschirm oder eine Liste vorweg gibt es nicht.

## 4. Inhalte und Favoriten

- **Mitgeliefert**: alle 100 Presets (hs7670 bis hs7769) mit den Paletten aus `Harmonograph/data/`. Damit läuft die App ohne jede Einrichtung.
- **Favoriten in der App**: **Wischen nach oben** markiert das aktuelle Modell mit der gerade sichtbaren Palette als Favorit (kurzes Herz-Symbol). Nochmal nach oben wischen hebt die Markierung auf. Im Menü lässt sich wählen, ob der Autopilot **alle** Modelle oder **nur Favoriten** zeigt.
- **Favoriten am Desktop**: Herz-Schalter in der ControlP5-Oberfläche. Er schreibt den aktuellen Stand als JSON (Schema 1.0, Palette inline) nach `data/favorites/`.
- **Sync später über Cloud**: Beide Seiten speichern Favoriten im selben Format, eine JSON-Datei pro Favorit. Für den späteren Sync reicht dann ein gemeinsamer Cloud-Ordner, den die App über die Ordnerauswahl des Systems einbindet. Bis dahin ist nichts zu übertragen; die App kommt mit den 100 Presets aus.

## 5. Autopilot

### 5.1 Ablauf einer Szene

Jedes Modell läuft als Szene ab:

1. **Langsames Entstehen**: Der Stift zieht die Kurve so, dass man der Maschine beim Zeichnen zusehen kann. Im Bildschirmschoner ist das der Hauptteil der Szene (Standard 3 Minuten, einstellbar 1 bis 15 Minuten). Optional ist die Maschine mit Armen eingeblendet. Während des Zeichnens zoomt und dreht die Kamera ganz langsam mit, sodass es nie ein Standbild gibt.
2. **Kamerafahrt** (Standard 1 Minute): langsamer Zoom in ein Detail und wieder heraus, gleichzeitig langsame Drehung, leichte Verschiebung. Die Zielpunkte werden aus der Kurve gewählt, z. B. Stellen hoher Liniendichte oder Krümmung, damit der Zoom auf etwas Interessantem landet.
3. **Farbfluss** (läuft parallel zu 2): Die Farbphase der Palette wandert langsam, die Farben scheinen entlang der Linie zu fließen.
4. **Übergang** zum nächsten Modell, siehe 5.2.

Danach folgt das nächste Modell, der Reihe nach oder gemischt.

### 5.2 Übergänge und Morphing

- **Morphing** (Standard): Die Maschinenparameter des alten und des neuen Modells werden über 20 bis 60 Sekunden ineinander überblendet: Arme, Drehzahlen, Basis, Canvas-Drehung, dazu die Palette. Die Kurve wird dabei laufend neu berechnet und verwandelt sich stetig. Danach beginnt das neue Modell mit dem langsamen Entstehen.
  - Drehzahlen werden so überblendet, dass die Kurve nicht wild flackert: Das Verhältnis der Drehzahlen wird interpoliert, nicht jeder Wert für sich.
  - Zwischenstellungen, die mechanisch unmöglich sind (die Arme erreichen sich nicht), werden erkannt. Die Überblendung nimmt dann einen Umweg über einen gültigen Zwischenwert (z. B. längere Arme 2), statt Lücken zu zeigen.
  - Damit das auf Altgeräten flüssig bleibt, wird während des Morphs mit geringerer Punktdichte gerechnet und nur einige Male pro Sekunde neu aufgebaut, dazwischen weich überblendet.
- Einfachere Alternativen, wählbar: Überblenden, Herauszoomen ins Dunkle, „Auflösen“ (die alte Kurve verschwindet rückwärts, während die neue beginnt).
- Beim Wischen per Hand gibt es immer einen kurzen Übergang (unter 1 Sekunde), kein langes Morphing.

### 5.3 Einstellungen

- Dauer des Entstehens, Dauer der Kamerafahrt, Übergangsart und Dauer
- Auswahl: alle Modelle / nur Favoriten; Reihenfolge der Reihe nach / zufällig
- Bewegungsstärke: ruhig / mittel / lebhaft
- Maschine einblenden ja/nein
- Palette automatisch wechseln: nie / pro Szene / alle n Minuten
- Helligkeit gedimmt; Nachtmodus nach Uhrzeit (z. B. 22 bis 7 Uhr gedimmt oder schwarz)
- Uhrzeit klein einblenden (optional)

## 6. Gesten

| Geste | Wirkung |
|---|---|
| Wischen links / rechts | nächstes / vorheriges Modell, mit kurzem Übergang |
| Wischen nach oben | Favorit setzen / aufheben (Modell + aktuelle Palette) |
| Tippen | nächste Palette |
| 2 Finger spreizen / zusammen | Zoom (0,5× bis 20×, um den Mittelpunkt der Finger) |
| 2 Finger drehen | Drehung |
| 2 Finger verschieben | Ausschnitt verschieben |
| Langes Drücken | halbtransparentes Menü: Autopilot/Betrachten, Pause, alle/nur Favoriten, Einstellungen |
| Zurück-Geste des Systems | Menü schließen bzw. App beenden |

Regeln dazu:

- **Autopilot pausiert** nach jeder Geste für 15 s (einstellbar) und übernimmt dann weich von der aktuellen Ansicht aus, ohne Sprung zurück.
- **Tippen reagiert sofort.** Deshalb gibt es keinen Doppeltipp, sonst müsste jeder Tipp 300 ms warten.
- **Wischen vs. Verschieben**: Ein Finger = Wischen, zwei Finger = Verschieben. So kommen sich die Gesten nicht in die Quere.
- **Randbereiche**: Bei Gestennavigation gehören der linke und rechte Rand sowie der untere Rand dem System. Wischen muss daher innerhalb der Fläche beginnen; die App zeigt beim ersten Start einen kurzen Hinweis.
- Palettenwechsel per Tippen ist nur Ansicht. Gespeichert wird er erst mit Wischen nach oben.

## 7. Bildschirmschoner und Bilderrahmen

### 7.1 Bildschirmschoner (DreamService)

- Android bietet unter *Einstellungen → Display → Bildschirmschoner* Bildschirmschoner von Apps an. Die App meldet dort „Harmonograph“ an; „Einstellungen“ öffnet die Autopilot-Einstellungen.
- Android startet Bildschirmschoner, wenn das Gerät **lädt** oder **angedockt** ist (je nach Einstellung). Seit Android 16 gibt es zusätzlich den Auslöser „aufrecht stehend beim Laden“. Ohne Laden startet ein Bildschirmschoner auf Telefonen nicht; das ist eine Systemvorgabe.
- Zwei Varianten, umschaltbar:
  - **Passiv** (Standard): Jede Berührung beendet den Bildschirmschoner, wie man es erwartet.
  - **Interaktiv**: Gesten wie oben; beenden über die Zurück-Geste oder die Ein-/Aus-Taste.

### 7.2 Bilderrahmen auf Altgeräten

Ein altes Telefon oder Tablet hängt dauerhaft am Ladekabel und zeigt nur noch Harmonographen.

- **Einrichtung in der App** (Menü → „Als Bilderrahmen verwenden“): Eine kurze Anleitung stellt Bildschirmschoner auf „Harmonograph“ und „beim Laden“, prüft die Display-Zeitüberschreitung und schlägt vor, Benachrichtigungstöne aus zu lassen. Wo Android das nicht per App erlaubt, öffnet sie die passende Systemseite.
- **Alternativ** einfach die App offen lassen: Im Autopiloten bleibt der Bildschirm an, solange das Gerät lädt (abschaltbar).
- **Display-Schutz**: schwarzer Hintergrund als Standard, die Bewegung verhindert ohnehin Standbilder, zusätzlich alle paar Minuten ein Versatz um wenige Pixel. Nachtmodus nach Uhrzeit (siehe 5.3).
- **Leistung auf Altgeräten**: Beim ersten Start misst die App kurz, wie schnell das Gerät ist, und wählt eine Qualitätsstufe:
  - *Hoch* (OpenGL ES 3): Fließkomma-Puffer für die feinen Überlagerungen, 60 fps.
  - *Mittel* (OpenGL ES 2): 8-Bit-Puffer, 30 fps. Etwas weniger weiche Verläufe bei sehr dichten Kurven.
  - *Sparsam* (OpenGL ES 2, z. B. Galaxy Tab 2): reduzierte Punktdichte, 20 bis 30 fps, Morphing mit längeren Pausen zwischen den Neuberechnungen.
  Die Stufe lässt sich in den Einstellungen ändern.
- **Referenzgerät Galaxy Tab 2** (2012, 7″ oder 10,1″): offiziell höchstens Android 4.2.2, Grafik PowerVR SGX540 mit OpenGL ES 2.0, 1 GB RAM, 1024 × 600 bzw. 1280 × 800 Pixel. Daraus folgen die Untergrenzen in 8.5. Im Vergleich zum Desktop ist das wenig, für eine Linienzeichnung mit langsamer Bewegung aber ausreichend: Eine Kurve hat in Tablet-Auflösung typischerweise einige zehntausend Punkte, das schafft der SGX540 flüssig.
- **Akku**: Ein Gerät, das jahrelang am Kabel hängt, kann aufquellen. Viele Geräte bieten „Laden bei 80 % stoppen“; die Einrichtung weist darauf hin, wo es das gibt.

## 8. Technik

### 8.1 Plattform und Sprache

| Option | Bewertung |
|---|---|
| **Native Android-App in Kotlin, ohne AndroidX (Empfehlung)** | Volle Kontrolle über Vollbild, Gesten, Bildschirmschoner (DreamService). Die Rechenlogik des Sketches ist reines Java und wird direkt mitbenutzt. Nur Framework-APIs, weil aktuelle AndroidX-Bibliotheken Android 4.2 nicht mehr unterstützen; die App ist klein genug, dass das nicht stört. |
| Processing for Android (Android Mode) | Würde den Sketch scheinbar wiederverwenden, aber ein Bildschirmschoner ist nur mit Umwegen möglich, und die Gesten müssten ohnehin neu geschrieben werden. |
| Flutter / Web-App | Bildschirmschoner nur über nativen Zusatzcode, Rechenkern müsste neu geschrieben werden. |

### 8.2 Aufbau im Repo und was geteilt wird

```
Harmonograph/            Desktop-Sketch (wie bisher)
  data/presets/          100 Presets       ┐ werden beim Build der App
  data/palettes/         Paletten          ┘ als Assets übernommen
  data/favorites/        neu: Favoriten vom Desktop
core/                    neu: gemeinsamer Rechenkern, reines Java
  Machine, PathTracer, Analysis, Palette, Params, Hash-Import
  Tests: Abgleich aller 100 Presets
android/                 neu: Gradle-Projekt der App
  render/                OpenGL-ES-Renderer
  show/                  Szenen, Kamerafahrt, Morphing, Gesten
  app/                   Vollbild-Activity, Menü, Einstellungen
  dream/                 DreamService
```

- **Geteilter Kern**: Die rechnenden Klassen wandern aus `Harmonograph/` nach `core/`. Damit nutzen Desktop und App **denselben Code**, keine Kopie. Dazu wird die einzige Processing-Abhängigkeit darin (`processing.data.JSONObject`) durch eine kleine Hülle ersetzt: Am Desktop steckt weiter Processing-JSON dahinter, auf Android `org.json`, das im System schon enthalten ist.
- Der Desktop bindet `core/` als JAR im `code/`-Ordner des Sketches ein (Processing lädt JARs von dort automatisch); ein kleines Build-Skript erzeugt es. Die Bedienung des Sketches ändert sich dadurch nicht.
- Rasterizer, PNG- und SVG-Writer, Exporter und Randomizer bleiben im Sketch, die App braucht sie nicht.
- Der Kern nutzt nur Java-APIs, die es schon unter Android 4.2 gibt (heute schon der Fall: keine Streams, kein `java.time`). Ein Build-Check stellt sicher, dass das so bleibt.
- Ein gemeinsamer Test prüft die Punkte aller 100 Presets, damit beide Seiten garantiert dieselbe Kurve zeigen.

Entschieden (11.12.): Der Umbau zu `core/` ist der erste Schritt. Vorschau und Export des Desktops müssen danach bitgenau gleich bleiben.

### 8.3 Darstellung

- Der Renderer läuft auf **OpenGL ES 2.0** (Galaxy Tab 2) und nutzt ES 3 nur, wo vorhanden, für die höhere Qualitätsstufe.
- Die Kurve wird im Hintergrund berechnet und als Vertex-Buffer auf die Grafikkarte geladen. Jeder Punkt trägt seinen Palettenwert (0..1), die Palette liegt als kleine Farbtextur (die vorhandene LUT mit 1024 Einträgen) daneben. Damit sind
  - Zoom, Drehung, Verschieben nur eine Matrix,
  - Palettenwechsel per Tippen nur ein Textur-Tausch, sofort sichtbar,
  - Farbfluss nur ein verschobener Phasenwert,
  - langsames Entstehen nur ein wachsender Ausschnitt des Buffers.
- **Deckkraft und Mischung**: Die Überlagerung vieler halbtransparenter Linien wird je nach Qualitätsstufe in einem Fließkomma- oder 8-Bit-Puffer aufaddiert; „normal“, „add“, „multiply“ werden als Blend-Modi abgebildet. Bitgenau zum Druck muss es nicht sein.
- **Strichstärke beim Zoom**: Standard „relativ zur Bildkante“ wie am Desktop. Option „haarfein“: Linien bleiben gleich dünn, beim Hineinzoomen erscheinen neue Details.
- **Detailtiefe beim Zoom**: Die Kurve wird für den größten Zoom des Autopiloten berechnet; bei stärkerem Hand-Zoom wird im Hintergrund nachgerechnet.

### 8.4 Immersives Vollbild

- System- und Navigationsleisten ausgeblendet; ein Wisch vom Rand holt sie kurz zurück (ab Android 4.4).
- Unter Android 4.2 gibt es dieses dauerhafte Ausblenden noch nicht: Im Bildschirmschoner ist das Bild trotzdem randlos, weil Android dort selbst Vollbild schaltet. In der offenen App erscheint die Navigationsleiste bei Berührung wieder und verschwindet nach ein paar Sekunden; die Leiste wird bis dahin abgedunkelt.
- Ausrichtung frei, die Zeichnung bleibt quadratisch zentriert, der freie Rand hat die Hintergrundfarbe. Die Kamera-Aussparung wird als Fläche mitgenutzt.

### 8.5 Zielgeräte und Verteilung

- **Ab Android 4.2 (API 17)**, damit das Galaxy Tab 2 mit seiner letzten offiziellen Version läuft. API 17 ist zugleich die Version, ab der es Bildschirmschoner gibt. Grafik ab **OpenGL ES 2.0**. Telefon und Tablet, Hoch- und Querformat.
- Folgen der niedrigen Untergrenze: keine AndroidX-Bibliotheken (siehe 8.1), und der spätere Cloud-Sync liest auf alten Geräten einen gewöhnlichen Ordner im Gerätespeicher, den eine Sync-App füllt (die Ordnerauswahl des Systems gibt es erst ab Android 5). Auf neueren Geräten wird die Ordnerauswahl genutzt.
- Gebaut wird mit aktuellem Android-Gradle-Plugin; ob es API 17 noch als Untergrenze akzeptiert, prüfe ich beim Aufsetzen des Projekts. Falls nicht, wird ein älteres Plugin für die App festgehalten.
- Verteilung: da laut Lizenz nur private Nutzung, als selbst signierte APK aus GitHub Releases (Build über GitHub Actions), kein Play Store.

## 9. Daten und Kompatibilität

- Favoriten, Presets und Paletten bleiben **Schema 1.0**, unbekannte Felder bleiben erhalten. Neue, rein darstellungsbezogene Felder nur unter einem Schlüssel `show`, den der Desktop ignoriert.
- Presets und Paletten gibt es nur einmal im Repo (`Harmonograph/data/`); der App-Build kopiert sie.

## 10. Phasen

| Phase | Inhalt | Ergebnis |
|---|---|---|
| 1 | `core/` aus dem Sketch herauslösen, Abgleichtest; Desktop: Herz-Schalter für Favoriten | gemeinsame Basis, Desktop unverändert bedienbar |
| 2 | App: Renderer, Autopilot mit langsamem Entstehen und Kamerafahrt, Gesten, Favoriten per Wischen, Bildschirmschoner, Qualitätsstufen | App läuft als Bildschirmschoner und Bilderrahmen |
| 3 | Morphing, weitere Übergänge, Bilderrahmen-Einrichtung, Nachtmodus | voller Autopilot |
| 4 | Favoriten-Sync über einen Cloud-Ordner | Desktop-Favoriten erscheinen in der App |

## 11. Entscheidungen

- 11.12.: Android nur Visualisierung; Erstellung und Druck am Desktop.
- 11.12.: Morphing ja; Favoriten per Wischen nach oben (App) und Herz-Schalter (Desktop); Cloud-Sync später; langsames Entstehen im Bildschirmschoner; Bilderrahmen auf Altgeräten; 100 Presets mitgeliefert; App als Unterordner im selben Repo.
- 11.12.: `core/` als erster Schritt; Referenz-Altgerät Galaxy Tab 2 → Android 4.2, OpenGL ES 2.0.

Keine offenen Fragen.
