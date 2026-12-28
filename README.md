# Harmonograph

Processing-4-Sketch (Java), der eine Zeichenmaschine mit zwei Armen und drehender Zeichenfläche simuliert, nach dem Prinzip von [htmlspirograph.com](https://htmlspirograph.com). Erweitert um parametrisierbare Farbpaletten, 16-Bit-PNG mit 360 dpi, SVG, MP4 des Zeichenvorgangs und eingebettete Parameter.

Neben dem Harmonographen gibt es vier weitere Modi (Liste *Mode* im Bereich *Machine*; die Oberfläche ist englisch beschriftet):

- **Spirograph**: Zahnräder rollen in einer Kette: Rad 1 rollt innen (Hypotrochoide) oder außen (Epitrochoide, Schalter *Wheel rolls outside*) am festen Ring mit *R* Zähnen, Rad 2 ebenso an Rad 1 und so weiter. *Number of wheels* fügt Räder an oder entfernt sie, *Edit wheel no.* wählt das Rad für Lage, Zähne und Tempo (Umlauf um das vorige Rad, in dessen mitdrehendem System). Der Stift sitzt im Abstand *d* vom Mittelpunkt des letzten Rads. Mit einem Rad schließt sich die Figur nach r / ggT(R, r) Umläufen.
- **Epizykel**: beliebig viele verkettete Kreise mit Radius, Frequenz (RPM) und Phase. *Number of circles* fügt Kreise an oder entfernt sie (der Regler hat immer Platz für 4 weitere), *Edit circle no.* wählt den Kreis für die drei Regler darunter. Sind alle Frequenzen ≡ 1 (mod s), hat das Bild s-zählige Symmetrie; eine leicht verstimmte Frequenz (z. B. 6.02 statt 6) lässt die Figur langsam kreisen und zu einer Rosette zusammenwachsen.
- **Maurer-Rose**: Punkte der Rose r = sin(*n*·θ) im festen Winkelschritt *d* (Grad) werden mit geraden Linien verbunden. *Petals n* und *Angle step d* bestimmen die Figur; unter den Reglern steht, nach wie vielen Linien sie sich schließt (360 / ggT(d, 360), bei ungeradem n reicht die halbe Runde). *Draw the rose too* zieht danach die Rose selbst nach, *Speed* sind Durchläufe pro Minute (negativ läuft rückwärts). Klassiker: n = 2, d = 39 und n = 6, d = 71. Gebrochene Werte für n und d gehen im JSON.
- **Thomas-Attraktor**: chaotische Bahn im Raum nach dx/dτ = sin y − b·x, dy/dτ = sin z − b·y, dz/dτ = sin x − b·z, als Projektion gezeichnet. *Damping b* steuert das Verhalten (um 0,10 bis 0,21 chaotisch, darüber Schleifen, ab 1 ein Punkt), *Length* ist die gerechnete Zeit, *Speed* Zeiteinheiten pro Minute. *View: azimuth / elevation / roll* drehen die Ansicht (45° / 35,26° schaut entlang der Raumdiagonale, dann zeigt sich die dreizählige Symmetrie), *View spins* lässt die Ansicht beim Zeichnen langsam kreisen. Die Bahn wird mit `StrictMath` gerechnet, damit Desktop und App trotz Chaos dasselbe Bild zeigen. Die Einblendung (M) zeigt die Raumachsen.

**Drehtisch** (alle Modi): *Turntable RPM* dreht das Papier während des Zeichnens um die Bildmitte; beim Harmonographen ist das die drehende Zeichenfläche des Originals. Bei Spirograph, Epizykel, Maurer-Rose und Thomas-Attraktor verschiebt *Table offset X/Y* die Mechanik zusätzlich aus der Drehmitte. Drehzahlen wie 1/5 RPM halten die Periode kurz (kgV der Umläufe), krumme Werte füllen das Bild bis zur maximalen Laufzeit. Die Einblendung (M) zeigt die Drehmitte als kleines Kreuz.

Export, Farben, Favoriten, Laden aus PNG/SVG/JSON, Video und *Random* funktionieren in allen Modi. Beim Wechsel des Modus merkt sich das Programm die Maschine des alten Modus; zurückgeschaltet ist sie wieder da.

![Bedienoberfläche](docs/screenshot.png)

## Installation

1. [Processing 4](https://processing.org/download) installieren.
2. Über *Sketch > Bibliothek importieren > Bibliotheken verwalten* installieren (ControlP5 wird nicht mehr gebraucht, die Bedienelemente zeichnet der Sketch selbst):
   - **Video Export** (hamoid). Dafür muss [ffmpeg](https://ffmpeg.org) installiert sein; beim ersten Video fragt die Bibliothek nach dem Pfad zu ffmpeg.
3. Ordner `Harmonograph/` in Processing öffnen und starten.
4. Für Exporte mit 42 cm Kante braucht der Sketch rund 300 MB Arbeitsspeicher, bei 59,4 cm rund 600 MB. Falls Processing einen Speicherfehler meldet: *Datei > Einstellungen > Maximal verfügbaren Speicher erhöhen* auf 2048 MB.

## Bedienung

Regler: klicken oder ziehen setzt den Wert, mit gedrückter Umschalttaste zehnmal feiner; Mausrad ändert in kleinen Schritten; Doppelklick öffnet ein Eingabefeld für einen genauen Wert (Enter übernimmt, Esc bricht ab). Auswahllisten: ein Klick öffnet die Liste über allem anderen, Mausrad oder Pfeiltasten blättern, ein Buchstabe springt zum nächsten passenden Eintrag, ein Klick daneben oder Esc schließt sie, ohne etwas darunter auszulösen.


| Taste | Funktion |
|---|---|
| S | Speichern: PNG (16 Bit, 360 dpi) + SVG + JSON in `images/` |
| V | MP4 des Zeichenvorgangs in `images/` |
| R | Neu zeichnen (lädt auch Paletten neu) |
| L | PNG, SVG oder JSON laden (Parameter werden aus den Metadaten gelesen) |
| U | htmlspirograph-URL aus der Zwischenablage übernehmen |
| M | Mechanik einblenden (Arme, Zahnräder oder Kreise) |
| O | Galeriebild des Presets halbtransparent überlagern (Abgleich mit dem Original) |
| Z | Zufallsmaschine im aktiven Modus (Harmonograph: Randomizer D des Originals); Stift, Palette und Export bleiben |
| F | Favorit an/aus (wie der Schalter *Favourite* oben rechts) |

Die Vorschau rechnet nur in Fenstergröße. Erst beim Speichern wird dieselbe Geometrie in voller Größe neu gerechnet (Standard 42 × 42 cm bei 360 dpi = 5953 × 5953 px). Geometrie und Strichstärke sind relativ zur Bildkante, deshalb sieht der Export aus wie die Vorschau.

## Dateien

- `images/harmonograph_<yyyyMMdd-HHmmss>_<preset>.png|svg|json|mp4` (Lokalzeit, bei Kollision `-2`)
- PNG: 16 Bit RGB, `sRGB`-, `pHYs`- (360 dpi) und `iTXt`-Chunk `harmonograph:params` mit dem Parameter-JSON
- SVG: Maße in mm, JSON in `<metadata>`
- SVG Mono (Schalter im Export-Bereich, `export.svgMono`): SVG einfarbig schwarz auf weiß, ein Pfad, volle Deckkraft; PNG bleibt farbig
- JSON: dieselben Parameter plus `exportInfo` (Pixelmaß, dpi, Kante, Renderdauer …)
- Exportierte Parameter enthalten die aufgelöste Palette inline, jedes Bild ist damit für sich reproduzierbar.

## Favoriten

Der Schalter *Favourite (F)* speichert den aktuellen Stand als `data/favorites/fav_<name>_<fingerabdruck>.json` (Parameter mit aufgelöster Palette, wie beim Export). Ausschalten löscht die Datei wieder. Der Fingerabdruck steht für den Bildinhalt (Maschine, Stift samt Palette, Hintergrund); sobald ein Regler den Inhalt ändert, ist der Schalter aus, und bei Rückkehr zum gespeicherten Stand wieder an. Die Liste *Favourites* lädt einen gespeicherten Favoriten. Den Ordner liest später auch die Android-App ([Konzept](docs/android-konzept.md)).

## Presets und Paletten

- `data/presets/*.json`: alle 100 Galerie-Einträge, die im Quelltext von htmlspirograph.com stehen (hs7670 bis hs7769, Schema 1.0). Die Zuordnung der 20 Hash-Felder ist am Original-Skript geprüft (`source.mappingVerified: true`): live, Beschleunigung, Stift, Cut, Helligkeit, Canvas-Drehung, Basis X/Y, Handabstand, links Drehzahl/Arm 1/Arm 2, rechts Drehzahl/Arm 1/Arm 2/Verlängerung, linker Startwinkel, reserviert, Hash-Version, Prüfsumme.
- Drehzahlen: Das Original dreht pro Rechenschritt um `speedRpm` Grad (die Seite zeigt den Wert ×10 als „RPM“). Für die Form zählt nur das Verhältnis, deshalb werden die Werte unverändert übernommen. Die Mechanik (`core/…/Machine.java`) liefert für alle 100 Presets dieselben Punkte wie das Original.
- Weitere Presets für die neuen Modi: `spiro-*.json`, `epi-*.json`, `maurer-*.json` und `thomas-*.json`, mit Drehtisch `drehtisch-*.json`. Drehtisch: `machine.canvasRotationRpm` (alle Modi) und `machine.table.offsetX/offsetY` (alle Modi außer Harmonograph); fehlen die Felder, steht der Tisch still. Im Parameter-JSON steht dafür `machine.mode` (`spirograph` oder `epicycles`) mit dem Abschnitt `machine.spirograph` (`ringTeeth`, `penDistance`, `wheels` mit je `teeth`, `type` hypo/epi, `speedRpm`; das ältere Ein-Rad-Format mit `type`, `wheelTeeth`, `speedRpm` wird beim Laden übernommen) bzw. `machine.epicycles.circles` (je `radius`, `rpm`, `phaseDeg`); `maurer` hat `machine.maurer` mit `n`, `d` (Grad), `radius`, `speedRpm` und `showRose`; `thomas` hat `machine.thomas` mit `b`, `start` (`x`, `y`, `z`), `skip` (ungezeichneter Vorlauf), `duration`, `scale`, `speed`, `azimuthDeg`, `elevationDeg`, `rollDeg`, `spinRpm`. Fehlt `mode`, ist es ein Harmonograph; bestehende Presets und Favoriten bleiben dadurch unverändert gültig.
- **Farbvariante** (Liste *Colour variant* im Bereich *Pen and colour*, `pen.palette.variant`): wandelt jede Palette harmonisch ab, im OKLCh-Farbraum. *Lighter* (L' = 0,5 + 0,5 L, etwa für „Ink“ auf Schwarz), *Darker* (für weißen Grund), *Pastel*, *Analogous* (Farbton +30°), *Complementary* (+180°), *Triadic* (+120°). Im JSON bleiben die bisherigen Kennungen (`hell`, `dunkel`, `pastell`, `analog`, `komplementaer`, `triadisch`), damit alte Dateien gültig bleiben. Die Variante bleibt beim Palettenwechsel erhalten. Exporte enthalten die abgewandelten Farbstopps direkt.
- `data/palettes/*.json`: Farbstopps (`pos`, `color`, `alpha`), Interpolation `rgb|hsb|oklab`, Mapping `pathLength|time|angle|radius|speed|curvature`, `cycles`, `mirror`, `phase`. Eigene Paletten einfach als weitere Datei ablegen und *Redraw* drücken.

## Aufbau

| Datei | Aufgabe |
|---|---|
| `Harmonograph.pde` | Fenster, Aufbau der Oberfläche, Vorschau, Video |
| `Gui.java` | eigene Bedienelemente: Regler, Schalter, Knöpfe, Auswahllisten |
| `Params.java` | Parameter-JSON (Schema 1.0, Standardwerte, unbekannte Felder bleiben erhalten) |
| `CoreJson.java` | Brücke zwischen Parameter-JSON und gemeinsamem Rechenkern |
| `code/harmonograph-core.jar` | gemeinsamer Rechenkern, gebaut aus `core/` (siehe unten) |
| `Raster16.java` | eigener Rasterizer mit 16 Bit pro Kanal (Vorschau, PNG und Video nutzen ihn gleichermaßen) |
| `Drawing.java` | verbindet Pfad, Palette und Rasterizer |
| `PngIO.java` | 16-Bit-PNG-Writer mit Chunks, Metadaten-Leser |
| `SvgWriter.java` | SVG mit Farbgruppen und Douglas-Peucker |
| `Exporter.java` | Export in voller Größe, Dateinamen, Sidecar-JSON |
| `Favorites.java` | Favoriten in `data/favorites/`, Fingerabdruck des Bildinhalts |
| `Library.java` | Presets, Paletten, Laden aus Dateien, Import von htmlspirograph-URLs |
| `Randomizer.java` | Zufallsmaschine, portiert aus dem Original (Variante D) |

### Gemeinsamer Rechenkern `core/`

Die rechnenden Klassen liegen in `core/src/main/java/harmonograph/core/`, damit Desktop-Sketch und die geplante Android-App ([Konzept](docs/android-konzept.md)) denselben Code nutzen. Reines Java 8, ohne Processing und ohne JSON:

| Datei | Aufgabe |
|---|---|
| `Generator.java` | gemeinsame Schnittstelle aller Modi (Stiftposition, Periode, Drehzahlen) und Drehtisch |
| `Machine.java` | Harmonograph: Kurbeln, Gelenk (Kreisschnitt), Stift, drehende Zeichenfläche, Periode |
| `Epicycles.java` | Epizykel: verkettete Kreise |
| `Spirograph.java` | Spirograph als Sonderfall zweier Kreise (Hypo-/Epitrochoide) |
| `Maurer.java` | Maurer-Rose: Linienzug auf der Rose, optional die Rose selbst; meldet Ecken an den PathTracer |
| `Thomas.java` | Thomas-Attraktor: RK4-Bahn, Hermite-Interpolation, Projektion mit Blickwinkel |
| `Modes.java` | baut den Generator des Modus aus dem Parameter-JSON (Desktop und App gleich) |
| `PathTracer.java` | Kurve mit adaptiver Schrittweite (höchstens 0,5 px pro Segment) |
| `Analysis.java` | auflösungsunabhängige Voranalyse (Maßstab, Länge, Geschwindigkeit) |
| `Palette.java` | Paletten, Farbräume, Farbtabelle |
| `HashImport.java` | Hash von htmlspirograph.com lesen, Feldzuordnung |
| `ColorMapping.java` | Farbsteuergröße (Weglänge, Zeit, Winkel, Radius, Tempo, Krümmung) |

Processing lädt `Harmonograph/code/harmonograph-core.jar` automatisch; das JAR ist eingecheckt, für den normalen Gebrauch ist also nichts zu tun. Nach Änderungen in `core/` neu bauen mit `sh core/build.sh` (JDK 8 oder neuer). Das Skript führt vorher die Tests aus: Periode, Länge, Radius und 64 Stiftpositionen aller 100 Presets gegen `core/src/test/resources/golden.txt` sowie Spirograph und Epizykel gegen die geschlossenen Formeln (`ModesTest`).

## Android-App

`android/` enthält die App zur reinen Visualisierung ([Konzept](docs/android-konzept.md)): Autopilot mit langsamem Entstehen, Kamerafahrt und Farbfluss, Betrachten von Hand, Gesten, Favoriten und Android-Bildschirmschoner. Ab Android 8 mit OpenGL ES 3.2.

- Die App nutzt die Quellen aus `core/` direkt und kopiert Presets und Paletten beim Build aus `Harmonograph/data/`.
- Gebaut wird über GitHub Actions (*Android und Rechenkern*); die APK liegt dort als Artefakt *harmonograph-debug-apk*. Lokal: Android Studio mit dem Ordner `android/` öffnen.
- Favoriten der App liegen im App-Speicher im selben Format wie `data/favorites/`; der Fingerabdruck ist auf beiden Seiten gleich. Sync per Cloud folgt später.

| Geste | Wirkung |
|---|---|
| Wischen links / rechts | anderes Modell |
| Wischen nach oben | Favorit an/aus |
| Wischen nach unten | nächste Farbvariante (heller, dunkler, Pastell, analog, komplementär, triadisch) |
| Tippen | nächste Palette |
| Zwei Finger | Zoom, Drehung, Verschieben |
| Langes Drücken | Menü: Autopilot/Betrachten, nur Favoriten, Einstellungen |

Die App zeigt alle mitgelieferten Presets, also auch Spirograph, Epizykel, Maurer-Rose, Thomas-Attraktor und Drehtisch. Dunkle Paletten wie „Ink“ hellt sie auf schwarzem Grund automatisch auf (Einstellung *Farben > Dunkle Paletten aufhellen*, an). Favoriten speichern die Palette wie gewählt, ohne diese Aufhellung.

## Lizenz

Nur zur privaten Nutzung, als Basis für Erweiterungen und Selbstdruck. Die Vorlage „HTML SPIROGRAPH 1.2“ stammt von Abel Vincze; die Galerie-Presets von den jeweiligen Einsendern.
