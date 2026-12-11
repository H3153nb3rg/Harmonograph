# Harmonograph für Android: Konzept

Stand: 11.12.2026 · Status: Entwurf zur Diskussion, noch kein Code

Dieses Dokument beschreibt eine Android-App auf Basis des bestehenden Processing-Sketches (`Harmonograph/`). Fragen an dich sind mit **❓** markiert; Antworten gern direkt darunter oder als Kommentar im Pull Request.

---

## 1. Ziel in einem Satz

Die Android-App ist **reine Visualisierung**: Sie zeigt die am Desktop erstellten Favoriten bewegt im Vollbild, von Hand durchgeblättert oder automatisch, auch als Android-Bildschirmschoner. Erstellt, bearbeitet und für den Druck exportiert wird weiterhin nur in der Desktop-App.

## 2. Aufgabenteilung

| | Desktop (Processing) | Android |
|---|---|---|
| Maschinen bauen, Parameter, Zufall | ✓ | – |
| Paletten anlegen | ✓ | nur auswählen |
| Druck-Export PNG 16 Bit / SVG, Video | ✓ | – |
| Favoriten festlegen | ✓ | übernehmen, Reihenfolge |
| Bewegte Darstellung, Bildschirmschoner | – | ✓ |

## 3. Zwei Modi

| | Betrachten | Autopilot / Bildschirmschoner |
|---|---|---|
| Zweck | Favoriten von Hand durchblättern | Favoriten laufen von selbst |
| Bildschirm | Immersives Vollbild | Immersives Vollbild |
| Bewegung | Zeichnet einmal, dann still; Ansicht per Gesten | Zeichnen, Zoom, Drehung, Farbfluss, Übergänge |
| Gesten | Wischen = anderes Modell, Tippen = Palette, 2 Finger = Zoom/Drehung | dieselben; der Autopilot pausiert kurz und übernimmt dann wieder |
| Einstieg | App-Symbol | Taste „Autopilot“, eigenes Launcher-Symbol, oder Systemeinstellung *Bildschirmschoner* |

Beide Modi sind derselbe Bildschirm; der Autopilot ist im Grunde „Betrachten, nur fährt die App selbst“. Ein Wechsel geht jederzeit über das Menü (langes Drücken).

## 4. Favoriten vom Desktop

Der Desktop-Sketch hat bisher **keine** Favoritenfunktion, nur 100 Presets, Paletten und gespeicherte Dateien. Da die Favoriten am Desktop entstehen, braucht der Desktop eine kleine Ergänzung:

- **Desktop**: Taste **F** (und Schalter in der Oberfläche) legt den aktuellen Stand als Favorit in `data/favorites/` ab, eine JSON-Datei pro Favorit (Schema 1.0, Palette inline aufgelöst, wie beim Export). Zusätzlich lässt sich jedes bereits gespeicherte PNG/SVG/JSON als Favorit verwenden, weil die Parameter darin eingebettet sind.
- **Übertragung aufs Gerät**, drei Wege, alle ohne Server:
  1. Den Ordner `favorites/` per USB, Cloud-Ordner oder Nextcloud auf das Gerät legen und in der App einmal als Quelle auswählen (Ordnerzugriff des Systems). Die App liest ihn bei jedem Start neu ein, neue Favoriten erscheinen also automatisch.
  2. Einzelne JSON/PNG/SVG-Dateien über den Teilen-Dialog an die App schicken.
  3. htmlspirograph-Links aus dem Browser an die App teilen (gleicher Hash-Import wie am Desktop).
- **In der App**: Liste der Favoriten mit Vorschaubild, Reihenfolge per Ziehen, einzelne ausblenden. Keine Parameter-Bearbeitung.
- **Startzustand**: Eine Auswahl der 100 Presets ist mitgeliefert, damit die App sofort etwas zeigt, solange noch keine eigenen Favoriten übertragen sind.

## 5. Autopilot

### 5.1 Ablauf einer Szene

Jeder Favorit läuft als Szene mit vier Phasen ab:

1. **Zeichnen** (Standard 20 s): Der Stift zieht die Kurve, optional mit eingeblendeter Maschine. Die Geschwindigkeit folgt einer sanften Kurve (langsam anfangen, schneller werden, langsam enden).
2. **Kamerafahrt** (Standard 40 s): langsamer Zoom in ein Detail und wieder heraus, gleichzeitig langsame Drehung, leichte Verschiebung. Die Zielpunkte werden aus der Kurve gewählt, z. B. Stellen hoher Liniendichte oder Krümmung, damit der Zoom auf etwas Interessantem landet.
3. **Farbfluss** (läuft parallel zu 2): Die Farbphase der Palette wandert langsam, die Farben scheinen entlang der Linie zu fließen.
4. **Übergang** (Standard 3 s): Überblenden, Herauszoomen ins Dunkle oder „Auflösen“, bei dem die alte Kurve rückwärts verschwindet, während die neue beginnt.

Danach folgt der nächste Favorit, der Reihe nach oder gemischt.

### 5.2 Einstellungen

- Dauer pro Szene, Reihenfolge (Liste / Zufall), Bewegungsstärke (ruhig / mittel / lebhaft)
- Zeichnen zeigen ja/nein, Maschine einblenden ja/nein
- Palette automatisch wechseln: nie / pro Szene / alle n Sekunden
- Übergangsart
- Helligkeit gedimmt (für Nacht und OLED)
- Uhrzeit einblenden (klein, optional, für den Bildschirmschoner)

### 5.3 Später möglich: Morphing

Statt harter Übergänge die Maschinenparameter zweier Favoriten ineinander überblenden; die Kurve verwandelt sich dann stetig. Das sieht oft spektakulär aus, kann aber durch „unmögliche“ Zwischenstellungen (kein Kreisschnitt der Arme) Lücken bekommen. Deshalb als eigene Übergangsart in einer späteren Phase.

❓ **Morphing interessant?** Dann plane ich es für Phase 2 ein.

## 6. Gesten (beide Modi)

| Geste | Wirkung |
|---|---|
| Wischen links / rechts | nächstes / vorheriges Modell (Favorit), mit kurzem Übergang |
| Tippen | nächste Palette (über alle Paletten) |
| 2 Finger spreizen / zusammen | Zoom (0,5× bis 20×, um den Mittelpunkt der Finger) |
| 2 Finger drehen | Drehung |
| 2 Finger verschieben | Ausschnitt verschieben |
| Langes Drücken | halbtransparentes Menü: Betrachten/Autopilot, Pause, Favoritenliste, Einstellungen, Beenden |
| Zurück-Geste des Systems | Menü bzw. App beenden |

Regeln dazu:

- **Autopilot pausiert** nach jeder Geste für 15 s (einstellbar) und übernimmt dann weich von der aktuellen Ansicht aus, ohne Sprung zurück.
- **Tippen reagiert sofort.** Deshalb gibt es keinen Doppeltipp, sonst müsste jeder Tipp 300 ms warten. Ansicht zurücksetzen geht über das Menü oder automatisch beim nächsten Modell.
- **Wischen vs. Verschieben**: Ein Finger = Wischen (Modellwechsel), zwei Finger = Verschieben. So kommen sich die Gesten nicht in die Quere.
- **Randbereiche**: Bei Gestennavigation gehört ein schmaler Streifen am linken und rechten Rand dem System (Zurück-Geste). Wischen für den Modellwechsel muss daher innerhalb der Fläche beginnen; die App zeigt beim ersten Start einen kurzen Hinweis.
- Palettenwechsel per Tippen ist nur Ansicht und ändert den Favoriten nicht. Die App merkt sich aber pro Favorit die zuletzt gewählte Palette (abschaltbar).

## 7. Technik

### 7.1 Plattform und Sprache

| Option | Bewertung |
|---|---|
| **Kotlin, native Android-App (Empfehlung)** | Volle Kontrolle über Vollbild, Gesten, Bildschirmschoner (DreamService) und Ordnerzugriff. Die Rechenlogik des Sketches ist reines Java und lässt sich fast 1:1 übernehmen. |
| Processing for Android (Android Mode) | Würde den Sketch scheinbar wiederverwenden, aber ein Bildschirmschoner ist nur mit Umwegen möglich, und die Gesten müssten ohnehin neu geschrieben werden. |
| Flutter / Web-App | Bildschirmschoner nur über nativen Zusatzcode, Rechenkern müsste neu geschrieben werden. Kein Vorteil für eine App, die nur auf Android laufen soll. |

### 7.2 Aufbau

```
android/
  core/      reines Kotlin/Java, ohne Android: Machine, PathTracer, Analysis,
             Palette, Params, Hash-Import (aus dem Sketch übernommen)
  render/    OpenGL-ES-3-Renderer: Kurve als Dreiecksband, Palette als Textur
  show/      Szenenablauf, Kamerafahrt, Übergänge, Gestensteuerung
  app/       Vollbild-Activity, Menü, Favoritenliste, Einstellungen
  dream/     DreamService, nutzt show/ und render/
```

- **core**: nur der Teil des Sketches, der rechnet. Rasterizer, PNG- und SVG-Writer, Exporter und Randomizer bleiben auf dem Desktop. `processing.data.JSONObject` wird durch eine Android-taugliche JSON-Bibliothek ersetzt, sonst bleibt der Code gleich. Ein Test vergleicht für alle 100 Presets die Punkte mit dem Desktop-Sketch, damit beide Seiten garantiert dieselbe Kurve zeigen.
- **render**: Die Kurve wird **einmal** im Hintergrund berechnet und als Vertex-Buffer auf die Grafikkarte geladen. Jeder Punkt trägt seinen Palettenwert (0..1), die Palette selbst liegt als kleine Farbtextur (die vorhandene LUT mit 1024 Einträgen) daneben. Damit sind
  - Zoom, Drehung, Verschieben nur eine Matrix → flüssige 60 fps auch auf schwachen Geräten,
  - Palettenwechsel per Tippen nur ein Textur-Tausch → sofort sichtbar,
  - Farbfluss nur ein verschobener Phasenwert → kostet nichts,
  - „Zeichnen“ nur ein wachsender Ausschnitt des Buffers.
- **Deckkraft und Mischung**: Die Überlagerung vieler halbtransparenter Linien, die die Bilder so plastisch macht, wird in einem Fließkomma-Framebuffer (RGBA16F) aufaddiert. Das kommt dem 16-Bit-Rasterizer des Desktops sehr nahe; „normal“, „add“, „multiply“ werden als Blend-Modi abgebildet. Bitgenau zum Druck muss es nicht sein, es ist Bildschirmdarstellung.
- **Strichstärke beim Zoom**: Standard „relativ zur Bildkante“ wie am Desktop (Linien werden beim Zoomen dicker, wie unter einer Lupe). Option „haarfein“: Linien bleiben gleich dünn, beim Hineinzoomen erscheinen neue Details.
- **Detailtiefe beim Zoom**: Der PathTracer arbeitet adaptiv (höchstens 0,5 px pro Segment). Die Kurve wird für den größten Zoom des Autopiloten berechnet; bei stärkerem Hand-Zoom wird im Hintergrund nachgerechnet und ausgetauscht.

### 7.3 Immersives Vollbild

- System- und Navigationsleisten ausgeblendet; ein Wisch vom Rand holt sie kurz zurück, danach verschwinden sie wieder.
- Bildschirm bleibt an, solange die App im Vordergrund ist (abschaltbar im Modus Betrachten).
- Ausrichtung frei (Hoch- und Querformat), die Zeichnung bleibt quadratisch zentriert, der freie Rand hat die Hintergrundfarbe. Die Kamera-Aussparung (Notch) wird als Fläche mitgenutzt.

### 7.4 Bildschirmschoner (DreamService)

- Android bietet unter *Einstellungen → Display → Bildschirmschoner* Bildschirmschoner von Apps an. Die App meldet dort „Harmonograph“ an; „Einstellungen“ öffnet direkt die Autopilot-Einstellungen.
- Android startet Bildschirmschoner, wenn das Gerät **lädt** oder **angedockt** ist (je nach Einstellung). Seit Android 16 gibt es zusätzlich den Auslöser „aufrecht stehend beim Laden“. Ohne Laden startet ein Bildschirmschoner auf Telefonen nicht; das ist eine Systemvorgabe.
- Zwei Varianten, umschaltbar:
  - **Passiv** (Standard): Jede Berührung beendet den Bildschirmschoner, wie man es erwartet.
  - **Interaktiv**: Gesten wie oben; beenden über die Zurück-Geste oder die Ein-/Aus-Taste.
- **OLED-Schutz**: schwarzer Hintergrund als Standard, die Kamerafahrt verhindert ohnehin Standbilder; zusätzlich wird alle paar Minuten der Bildmittelpunkt um wenige Pixel versetzt. Option „gedimmt“.
- **Energie**: Kurven werden vorab berechnet, danach zeichnet nur die Grafikkarte, im Bildschirmschoner gedrosselt auf 30 fps (einstellbar).

### 7.5 Zielgeräte und Verteilung

- Vorschlag: ab Android 10 (deckt praktisch alle aktiven Geräte ab), Telefon und Tablet.
- Verteilung: da laut Lizenz nur private Nutzung, als selbst signierte APK aus GitHub Releases (Build über GitHub Actions), kein Play Store.

❓ **Welche Geräte** sollen es sein (Telefon, Tablet, vielleicht ein altes Tablet als Bilderrahmen an der Wand)? Das beeinflusst vor allem den Fokus auf den Bildschirmschoner.

## 8. Daten und Kompatibilität

- Favoriten, Presets und Paletten bleiben **Schema 1.0**, unbekannte Felder bleiben erhalten. Neue, rein darstellungsbezogene Felder (z. B. eigene Szenen-Dauer) nur unter einem Schlüssel `show`, den der Desktop ignoriert.
- Die mitgelieferten Presets und Paletten werden beim Build aus `Harmonograph/data/` übernommen, es gibt keine zweite Kopie im Repo.
- Eigene Paletten aus `data/palettes/` kommen über denselben Weg wie die Favoriten aufs Gerät (Ordner oder Teilen).

## 9. Phasen

| Phase | Inhalt | Ergebnis |
|---|---|---|
| 0 | Desktop: Favoriten speichern (Taste F, `data/favorites/`) | Favoriten entstehen dort, wo gezeichnet wird |
| 1 | core portieren + Abgleichtest, GL-Renderer, Betrachten und Autopilot, Gesten, Bildschirmschoner, Favoriten-Ordner und Teilen | Die App ist vollständig benutzbar |
| 2 | Morphing, weitere Übergänge, Feinschliff der Kamerafahrt | Mehr Abwechslung im Autopiloten |

## 10. Offene Fragen

1. ❓ Morphing zwischen Favoriten einplanen?
2. ❓ Zielgeräte?
3. ❓ Übertragung der Favoriten: Reicht ein synchronisierter Ordner (z. B. per Cloud), oder lieber nur Teilen einzelner Dateien?
4. ❓ Code für die App als Unterordner `android/` in diesem Repo (Vorschlag, damit Presets, Paletten und der Abgleichtest an einer Stelle liegen) oder eigenes Repo?
