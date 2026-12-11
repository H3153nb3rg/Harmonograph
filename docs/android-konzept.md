# Harmonograph für Android: Konzept

Stand: 11.12.2026 · Status: Entwurf zur Diskussion, noch kein Code

Dieses Dokument beschreibt eine Android-App auf Basis des bestehenden Processing-Sketches (`Harmonograph/`). Fragen an dich sind mit **❓** markiert; Antworten gern direkt darunter oder als Kommentar im Pull Request.

---

## 1. Ziel in einem Satz

Eine App mit zwei Modi: **Studio** (die Funktionen des Desktop-Sketches, für Touch umgebaut) und **Show** (automatische, ruhige Visualisierung der Favoriten im Vollbild, die auch als Android-Bildschirmschoner läuft).

## 2. Überblick

| | Studio | Show / Bildschirmschoner |
|---|---|---|
| Zweck | Maschinen bauen, Paletten wählen, speichern | Favoriten ansehen, nebenbei laufen lassen |
| Bildschirm | Zeichnung + ausklappbare Bedienfelder | Immersives Vollbild, keine Bedienelemente |
| Bewegung | Zeichnet einmal, dann still | Zeichnen, Zoom, Drehung, Farbfluss, Übergänge |
| Gesten | Pinch/Drehen für Ansicht, Regler für Parameter | Wischen = anderes Modell, Tippen = Palette, 2 Finger = Zoom/Drehung |
| Einstieg | App-Symbol | Taste „Show“ im Studio, eigenes Launcher-Symbol, oder Systemeinstellung *Bildschirmschoner* |

## 3. Favoriten (neu)

Der Desktop-Sketch hat bisher **keine** Favoritenfunktion, nur 100 Presets, Paletten und gespeicherte Dateien. Für die Show braucht es eine Auswahl, deshalb:

- Ein Favorit ist ein vollständiges Parameter-JSON (Schema 1.0, wie die Presets und der Sidecar-JSON), also Maschine **und** Palette, Stift, Hintergrund.
- Sterne-Taste im Studio speichert den aktuellen Stand als Favorit. Presets lassen sich in der Preset-Übersicht direkt mit Stern markieren.
- Ablage: ein Ordner `favorites/` im App-Speicher, eine JSON-Datei pro Favorit, plus `favorites.json` mit Reihenfolge und Show-Einstellungen pro Eintrag (optional: eigene Dauer, eigene Kamerabewegung, „Palette nicht wechseln“).
- Austausch mit dem Desktop: Import/Export als ZIP oder einzelne JSON/PNG/SVG-Dateien über den Android-Teilen-Dialog. Da PNG und SVG die Parameter schon eingebettet tragen, lässt sich jedes Desktop-Bild als Favorit importieren.
- Startzustand: eine kuratierte Auswahl aus den 100 Presets ist vormarkiert, damit die Show sofort etwas zeigt.

❓ **Soll der Desktop-Sketch dieselbe Favoritenfunktion bekommen** (Taste F, Ordner `data/favorites/`)? Dann wäre der Ordner direkt austauschbar.

## 4. Modus 1: Studio

Funktionsumfang wie der Desktop-Sketch, angepasst an Touch:

- **Zeichenfläche** füllt den Bildschirm. Pinch zoomt, zwei Finger drehen, ein Finger verschiebt. Doppeltipp setzt die Ansicht zurück. Das ändert nur die Ansicht, nicht die Parameter (wie `render.zoom` am Desktop).
- **Bedienfelder** als Bottom Sheet (Telefon) bzw. Seitenleiste (Tablet, Querformat), gegliedert wie die ControlP5-Oberfläche:
  - *Maschine*: Zeichenfläche RPM, Basis X/Y, Handabstand, links/rechts Drehzahl, Arm 1, Arm 2, Winkel, Verlängerung
  - *Stift & Farbe*: Palette, Farbe nach (Mapping), Mischung, Deckkraft, Strichstärke, Farbzyklen, Farbphase, Hintergrund schwarz/weiß
  - *Ansicht*: Maschine einblenden, Live-Zeichnen mit Beschleunigung, max. Laufzeit
  - *Export*: Kante, dpi, Rand, SVG Mono, Video-Dauer
- Regler mit Feinmodus: langes Drücken auf einen Wert öffnet ein Eingabefeld; Wischen auf dem Regler mit zweitem Finger = feine Schritte.
- **Preset-Übersicht** als Raster mit Vorschaubildern (beim ersten Start einmal berechnet und zwischengespeichert), Suche nach Name, Filter „nur Favoriten“.
- **Zufall (D)**: eigene Taste, zusätzlich Schütteln des Geräts (abschaltbar).
- **htmlspirograph-Links**: aus der Zwischenablage einfügen und als Ziel im Teilen-Dialog, d. h. ein Link aus dem Browser lässt sich direkt an die App teilen.
- **Laden**: PNG, SVG, JSON über die Dateiauswahl des Systems.
- **Speichern & Teilen**: PNG (16 Bit, Metadaten), SVG, JSON in `Bilder/Harmonograph/`, gleiche Dateinamen wie am Desktop. Danach direkt teilen.
- **Video**: MP4 des Zeichenvorgangs über den Hardware-Encoder des Geräts (MediaCodec), ohne ffmpeg.
- **Galerie-Überlagerung (Taste O)** entfällt, weil sie nur zum Abgleich mit dem Original diente.

### Export-Größe auf dem Telefon

Ein A2-Export (5953 × 5953 px, 16 Bit) braucht am Desktop rund 300 MB. Auf Mittelklasse-Telefonen ist das zu knapp. Vorschlag: Der Rasterizer rechnet in **Kacheln** (z. B. 1024 × 1024) und schreibt die PNG-Zeilen nacheinander. Damit bleibt der Speicherbedarf unter 50 MB, unabhängig von der Kante. Der Export läuft als Hintergrundauftrag mit Fortschrittsbenachrichtigung.

❓ **Brauchst du den Druck-Export (A2, 360 dpi) auf dem Telefon**, oder reicht dort Teilen in Bildschirmgröße und gedruckt wird weiter am Desktop? Ohne Druck-Export spart Phase 1 spürbar Aufwand.

## 5. Modus 2: Show

### 5.1 Ablauf einer Szene

Die Show spielt die Favoriten als Folge von Szenen. Jede Szene hat vier Phasen:

1. **Zeichnen** (Standard 20 s): Der Stift zieht die Kurve, optional mit eingeblendeter Maschine. Die Geschwindigkeit folgt einer sanften Kurve (langsam anfangen, schneller werden, langsam enden).
2. **Kamerafahrt** (Standard 40 s): langsamer Zoom in ein Detail und wieder heraus, gleichzeitig langsame Drehung, leichte Verschiebung. Die Zielpunkte werden aus der Kurve gewählt, z. B. Stellen hoher Liniendichte oder Krümmung, damit der Zoom auf etwas Interessantem landet.
3. **Farbfluss** (läuft parallel zu 2): Die Farbphase der Palette wandert langsam, die Farben scheinen entlang der Linie zu fließen. Das kostet keine Rechenzeit (siehe 7.2).
4. **Übergang** (Standard 3 s): Überblenden, Herauszoomen ins Dunkle oder „Auflösen“, bei dem die alte Kurve rückwärts verschwindet, während die neue beginnt.

Danach nächster Favorit, der Reihe nach oder gemischt.

### 5.2 Einstellungen der Show

- Dauer pro Szene, Reihenfolge (Liste / Zufall), Bewegungsstärke (ruhig / mittel / lebhaft)
- Zeichnen zeigen ja/nein, Maschine einblenden ja/nein
- Palette automatisch wechseln: nie / pro Szene / alle n Sekunden
- Übergangsart
- Helligkeit gedimmt (für Nacht und OLED)
- Uhrzeit einblenden (klein, optional, für den Bildschirmschoner)

### 5.3 Später möglich: Morphing

Statt harter Übergänge die Maschinenparameter zweier Favoriten ineinander überblenden. Die Kurve verwandelt sich dann stetig. Das sieht oft spektakulär aus, kann aber durch „unmögliche“ Zwischenstellungen (kein Kreisschnitt der Arme) Lücken bekommen. Deshalb als eigene Übergangsart in einer späteren Phase.

❓ **Morphing interessant?** Dann plane ich es für Phase 3 ein.

## 6. Gesten

### 6.1 Show (und interaktiver Bildschirmschoner)

| Geste | Wirkung |
|---|---|
| Wischen links / rechts | nächstes / vorheriges Modell (Favorit), mit kurzem Übergang |
| Tippen | nächste Palette (über alle Paletten der Bibliothek) |
| 2 Finger spreizen / zusammen | Zoom (0,5× bis 20×, um den Mittelpunkt der Finger) |
| 2 Finger drehen | Drehung |
| 2 Finger verschieben | Ausschnitt verschieben |
| Wischen hoch | Palette und Modell als Favorit speichern (kurzes Herz-Symbol) |
| Langes Drücken | halbtransparentes Menü: Pause, Show-Einstellungen, „Im Studio öffnen“, Beenden |
| Zurück-Geste des Systems | Show beenden |

Regeln dazu:

- **Autopilot pausiert** nach jeder Geste für 15 s (einstellbar) und übernimmt dann weich von der aktuellen Ansicht aus, ohne Sprung zurück.
- **Tippen reagiert sofort.** Deshalb gibt es in der Show keinen Doppeltipp, sonst müsste jeder Tipp 300 ms warten.
- **Wischen vs. Verschieben**: Ein Finger = Wischen (Modellwechsel), zwei Finger = Verschieben. So kommen sich die Gesten nicht in die Quere.
- **Randbereiche**: Bei Gestennavigation gehört ein schmaler Streifen am linken und rechten Rand dem System (Zurück-Geste). Wischen für den Modellwechsel muss daher innerhalb der Fläche beginnen; die App blendet beim ersten Start einen kurzen Hinweis ein.
- Palettenwechsel per Tippen ändert nur die Palette, nicht Mapping oder Zyklen des Favoriten. Gespeichert wird erst mit „Wischen hoch“.

### 6.2 Studio

Pinch, Drehen, Verschieben wie oben, aber ohne Modellwechsel per Wischen (das kollidiert mit Bottom Sheet und Reglern). Modellwechsel dort über die Preset-Übersicht.

## 7. Technik

### 7.1 Plattform und Sprache

| Option | Bewertung |
|---|---|
| **Kotlin, native Android-App (Empfehlung)** | Volle Kontrolle über Vollbild, Gesten, Bildschirmschoner (DreamService), Teilen-Dialog, Hintergrund-Export. Die Rechenlogik des Sketches ist reines Java und lässt sich fast 1:1 übernehmen. |
| Processing for Android (Android Mode) | Würde den Sketch scheinbar wiederverwenden, aber ControlP5 und Video Export laufen dort nicht, und ein Bildschirmschoner ist nur mit Umwegen möglich. Am Ende würde die Oberfläche ohnehin neu geschrieben. |
| Flutter / Web-App | Bildschirmschoner nur über nativen Zusatzcode, Rechenkern müsste neu geschrieben werden. Kein Vorteil für eine App, die nur auf Android laufen soll. |

### 7.2 Aufbau

```
harmonograph-android/
  core/      reines Kotlin/Java, ohne Android: Machine, PathTracer, Analysis,
             Palette, Params, Randomizer, Library-Logik, Hash-Import,
             Raster16 (gekachelt), PngIO, SvgWriter
  render/    OpenGL-ES-3-Renderer: Kurve als Dreiecksband, Palette als Textur
  show/      Szenenablauf, Kamerafahrt, Übergänge, Gestensteuerung
  app/       Studio-Oberfläche (Jetpack Compose), Favoriten, Teilen, Export
  dream/     DreamService, nutzt show/ und render/
```

- **core** wird aus dem Sketch übernommen. `processing.data.JSONObject` wird durch eine Android-taugliche JSON-Bibliothek ersetzt, sonst bleibt der Code gleich. Ein Test vergleicht für alle 100 Presets die Punkte mit dem Desktop-Sketch (wie bisher gegen das Original), damit beide Seiten garantiert dasselbe zeichnen.
- **render**: Die Kurve wird **einmal** berechnet (im Hintergrund) und als Vertex-Buffer auf die Grafikkarte geladen. Jeder Punkt trägt seinen Palettenwert (0..1). Die Palette selbst liegt als kleine Farbtextur (die vorhandene LUT mit 1024 Einträgen) daneben. Damit sind
  - Zoom, Drehung, Verschieben nur eine Matrix → flüssige 60 fps auch auf schwachen Geräten,
  - Palettenwechsel per Tippen nur ein Textur-Tausch → sofort sichtbar,
  - Farbfluss nur ein verschobener Phasenwert → kostenlos,
  - „Zeichnen“ nur ein wachsender Ausschnitt des Buffers.
- **Deckkraft und Mischung**: Die Überlagerung vieler halbtransparenter Linien (das, was die Bilder so plastisch macht) wird in einem Fließkomma-Framebuffer (RGBA16F) aufaddiert und dann ausgegeben. Das entspricht dem 16-Bit-Rasterizer des Desktops; „normal“, „add“, „multiply“ werden als Blend-Modi abgebildet.
- **Strichstärke beim Zoom**: Standard „relativ zur Bildkante“ wie am Desktop (Linien werden beim Zoomen dicker, wie bei einer Lupe). Option „haarfein“: Linien bleiben beim Zoomen gleich dünn, dann sieht man beim Hineinzoomen neue Details.
- **Detailtiefe beim Zoom**: Der PathTracer arbeitet adaptiv (höchstens 0,5 px pro Segment). Für die Show wird die Kurve für den größten Zoom des Autopiloten berechnet; bei stärkerem Hand-Zoom wird im Hintergrund nachgerechnet und ausgetauscht.
- Der Export (PNG/SVG) nutzt **nicht** den GL-Renderer, sondern den bewährten Rasterizer aus core, damit Exporte bitgenau zum Desktop passen.

### 7.3 Immersives Vollbild

- System- und Navigationsleisten ausgeblendet; ein Wisch vom Rand holt sie kurz zurück und sie verschwinden wieder.
- Bildschirm bleibt an, solange die Show läuft.
- Ausrichtung frei (Hoch- und Querformat), die Zeichnung bleibt quadratisch zentriert; der freie Rand ist Hintergrundfarbe. Die Kamera-Aussparung (Notch) wird als Fläche mitgenutzt.

### 7.4 Bildschirmschoner (DreamService)

- Android bietet unter *Einstellungen → Display → Bildschirmschoner* eigene Bildschirmschoner von Apps an. Die App meldet dort „Harmonograph“ an; „Einstellungen“ öffnet direkt die Show-Einstellungen.
- Android startet Bildschirmschoner, wenn das Gerät **lädt** oder **angedockt** ist (je nach Einstellung). Seit Android 16 gibt es zusätzlich den Auslöser „aufrecht stehend beim Laden“. Ohne Laden startet ein Bildschirmschoner auf Telefonen nicht; das ist eine Systemvorgabe.
- Zwei Varianten, umschaltbar:
  - **Passiv** (Standard): Jede Berührung beendet den Bildschirmschoner, wie man es erwartet.
  - **Interaktiv**: Gesten wie in der Show; beenden über die Zurück-Geste oder Ein-/Aus-Taste.
- **OLED-Schutz**: schwarzer Hintergrund als Standard, die Kamerafahrt verhindert ohnehin Standbilder; zusätzlich wird alle paar Minuten der Bildmittelpunkt um wenige Pixel versetzt. Option „gedimmt“.
- Energie: Die Kurven werden vorab berechnet; danach zeichnet nur die Grafikkarte, gedrosselt auf 30 fps im Bildschirmschoner (einstellbar).

### 7.5 Zielgeräte und Verteilung

- Vorschlag: ab Android 10 (deckt praktisch alle aktiven Geräte ab), optimiert für Telefon und Tablet.
- Verteilung: da laut Lizenz nur private Nutzung, als selbst signierte APK aus GitHub Releases (Build über GitHub Actions), kein Play Store.

❓ **Welche Geräte** sollen es sein (Telefon, Tablet, vielleicht ein altes Tablet als Bilderrahmen an der Wand)? Das beeinflusst Layout und den Fokus auf den Bildschirmschoner.

## 8. Daten und Kompatibilität

- Presets, Paletten und Parameter-JSON bleiben **Schema 1.0**, unbekannte Felder bleiben erhalten (wie am Desktop). Neue Felder nur unter einem eigenen Schlüssel `show` (z. B. Szenen-Dauer), die der Desktop ignoriert.
- Die 100 Presets und die Paletten werden beim Build aus `Harmonograph/data/` in die App übernommen, es gibt keine zweite Kopie im Repo.
- Eigene Paletten: als JSON importierbar; ein einfacher Paletten-Editor (Farbstopps verschieben) kommt in Phase 3.

## 9. Phasen

| Phase | Inhalt | Ergebnis |
|---|---|---|
| 1 | core portieren + Abgleichtest, GL-Renderer, Show mit vorgegebenen Favoriten, Gesten, Bildschirmschoner | Die App läuft als Show und Bildschirmschoner |
| 2 | Studio: Regler, Preset-Übersicht, Favoriten speichern, Zufall, Link-Import, Laden, Speichern/Teilen in Bildschirmgröße | Volle Bedienung auf dem Gerät |
| 3 | Gekachelter Druck-Export, Video (MediaCodec), Morphing, Paletten-Editor, Favoriten-Austausch mit dem Desktop | Funktionsgleich mit dem Desktop |

Phase 1 zuerst, weil Show und Bildschirmschoner das Neue an der Idee sind und am meisten von der Kurven-auf-der-Grafikkarte-Technik abhängen. Das Studio baut dann darauf auf.

## 10. Offene Fragen (Zusammenfassung)

1. ❓ Favoritenfunktion auch im Desktop-Sketch?
2. ❓ Druck-Export (A2, 360 dpi) auf dem Telefon nötig?
3. ❓ Morphing zwischen Favoriten einplanen?
4. ❓ Zielgeräte?
5. ❓ Eigenes Repo `harmonograph-android` oder Unterordner `android/` in diesem Repo? Vorschlag: Unterordner, damit Presets, Paletten und der Abgleichtest an einer Stelle liegen.
