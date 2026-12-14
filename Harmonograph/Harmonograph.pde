import com.hamoid.processing.videoExport.*;

import controlP5.*;
import harmonograph.core.*;

/**
 * Harmonograph
 *
 * Simulierte Zeichenmaschine mit zwei Armen und drehender Zeichenfläche
 * (Prinzip von htmlspirograph.com), mit Farbpaletten, 16-Bit-PNG mit 360 dpi,
 * SVG, MP4 des Zeichenvorgangs und eingebetteten Parametern.
 * Weitere Modi: Spirograph (Hypo-/Epitrochoide), Epizykel (Fourier-Kreise) und
 * Maurer-Rose (Punkte einer Rose r = sin(n·θ) im Winkelabstand d, gerade verbunden)
 * und Thomas-Attraktor (chaotische Bahn im Raum, als Projektion).
 *
 * Benötigte Bibliotheken (Sketch > Bibliothek importieren > Bibliotheken verwalten):
 *   - ControlP5
 *   - Video Export (hamoid), dazu ffmpeg lokal installiert
 *
 * Tasten: S speichern, V Video, R neu zeichnen, L laden, U URL aus Zwischenablage,
 *         M Maschine einblenden, O Galeriebild überlagern, F Favorit an/aus
 */

import controlP5.*;
import com.hamoid.*;
import java.io.*;
import java.util.*;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;

ControlP5 cp5;
Library lib;
Favorites favs;
Params params;
Palette palette;
Generator machine;
Analysis analysis;
Drawing preview;
PImage previewImg;
final Exporter exporter = new Exporter();
VideoJob videoJob;

String statusText = "";
long statusUntil = 0;
boolean dirty = true;
int dirtyAt = 0;
boolean updatingUI = false;
boolean showMachine = false;
boolean showGallery = false;
PImage galleryImg;

final int PANEL_W = 400;
int previewX, previewY, previewSize;

// Schieberegler: Name -> [JSON-Pfad, Beschriftung, min, max, Anzeigefaktor]
final LinkedHashMap<String, String[]> sliderDefs = new LinkedHashMap<String, String[]>();
// Schalter: Name -> JSON-Pfad
final LinkedHashMap<String, String> toggleDefs = new LinkedHashMap<String, String>();
// Regler und Schalter, die nur in bestimmten Modi sichtbar sind: Name -> Modi (durch Komma getrennt)
final HashMap<String, String> controlMode = new HashMap<String, String>();
String buildMode = null;  // Modus, dem beim Aufbau neue Regler zugeordnet werden
int epiSel = 0;           // Epizykel: gerade bearbeiteter Kreis (0-basiert)
int spiroSel = 0;         // Spirograph: gerade bearbeitetes Rad (0-basiert)
// Maschinenwerte der zuletzt benutzten anderen Modi, damit ein Wechsel hin und zurück nichts verliert
final HashMap<String, JSONObject> machineStash = new HashMap<String, JSONObject>();
final String[] MODE_LABELS = { "Harmonograph", "Spirograph", "Epizykel", "Maurer-Rose", "Thomas-Attraktor" };
// Anzeige zu Palette.VARIANTS
final String[] VARIANT_LABELS = { "Original", "Heller", "Dunkler", "Pastell", "Analog (+30°)", "Komplementär", "Triadisch (+120°)" };

void settings() {
  size(1320, 900);
  smooth(4);
}

void setup() {
  surface.setTitle("Harmonograph");
  surface.setResizable(false);
  lib = new Library(new File(dataPath("")));
  favs = new Favorites(new File(dataPath("")));
  previewSize = min(width - PANEL_W - 20, height - 20);
  previewX = PANEL_W + 10;
  previewY = (height - previewSize) / 2;
  buildUI();
  List<String> names = lib.presetNames();
  String start = null;
  for (String n : names) if (start == null || n.startsWith("hs")) start = n; // letztes Galerie-Preset
  if (start != null) loadPreset(start);
  else setParams(Params.defaults());
}

// ------------------------------------------------------------------ Zeichnen

void draw() {
  background(32);

  if (videoJob != null) {
    videoJob.run(40);
    if (videoJob.done) videoJob = null;
  }

  if (dirty && millis() - dirtyAt > 120) rebuildPreview();

  if (preview != null) {
    if (!preview.isDone()) {
      if (params.render().getBoolean("live", false)) {
        preview.step(Math.max(1L, (long) params.render().getDouble("acceleration", 500)));
      } else {
        int t0 = millis();
        while (millis() - t0 < 25 && preview.step(20000)) { }
      }
      preview.raster.toARGB(previewImg.pixels);
      previewImg.updatePixels();
    }
    image(previewImg, previewX, previewY);
    if (showGallery && galleryImg != null && galleryImg.width > 0) {
      tint(255, 128);
      image(galleryImg, previewX, previewY, previewSize, previewSize);
      noTint();
    }
    if (showMachine || (params.render().getBoolean("live", false) && !preview.isDone())) {
      drawMachine(g, preview, machine, preview.currentT(), 1);
    }
  }

  drawStatus();
}

void rebuildPreview() {
  dirty = false;
  try {
    machine = CoreJson.generator(params.machine());
    analysis = Analysis.of(machine, params.render().getDouble("maxMinutes", 5000));
    palette = lib.resolvePalette(params);
    preview = new Drawing(params, machine, analysis, palette, previewSize);
    if (previewImg == null) previewImg = createImage(previewSize, previewSize, RGB);
    previewImg.loadPixels();
    preview.raster.toARGB(previewImg.pixels);
    previewImg.updatePixels();
    String info = String.format(Locale.ROOT, "Periode %.2f min%s", analysis.period, analysis.truncated ? " (gekürzt)" : "");
    if (analysis.gaps > 0) info += ", " + analysis.gaps + "× mechanisch unmöglich (Stift abgehoben)";
    info = modeLabel(params.mode()) + " · " + info;
    setInfo(info);
    syncFavorite();
  } catch (Exception e) {
    showStatus("Fehler: " + e.getMessage());
    e.printStackTrace();
  }
}

/** Mechanik (Arme, Zahnräder oder Kreise) in Koordinaten der Zeichenfläche einzeichnen. */
void drawMachine(PGraphics pg, Drawing d, Generator gen, double t, float scaleFactor) {
  float ox = pg == g ? previewX : 0, oy = pg == g ? previewY : 0;
  pg.pushStyle();
  pg.pushMatrix();
  pg.translate(ox, oy);
  pg.strokeWeight(1.5f * scaleFactor);
  pg.noFill();
  if (gen instanceof Machine) drawArms(pg, d, (Machine) gen, t, scaleFactor);
  else if (gen instanceof Spirograph) drawGears(pg, d, (Spirograph) gen, t, scaleFactor);
  else if (gen instanceof Epicycles) drawCircles(pg, d, (Epicycles) gen, t, scaleFactor);
  else if (gen instanceof Maurer) drawRose(pg, d, (Maurer) gen, t, scaleFactor);
  else if (gen instanceof Thomas) drawAxes(pg, d, (Thomas) gen, t, scaleFactor);
  pg.popMatrix();
  pg.popStyle();
}

/** Harmonograph: Hände, Arme und Stift. */
void drawArms(PGraphics pg, Drawing d, Machine m, double t, float scaleFactor) {
  double[] tmp = new double[2];
  m.penOnCanvas(t, tmp);
  double a = m.lastCanvasAngle;
  float[] L = mp(d, m.lastL, a), R = mp(d, m.lastR, a), PL = mp(d, m.lastPL, a), PR = mp(d, m.lastPR, a);
  float[] J = mp(d, m.lastJ, a), S = mp(d, m.lastS, a);
  pg.stroke(255, 255, 255, 160);
  pg.ellipse(L[0], L[1], 8 * scaleFactor, 8 * scaleFactor);
  pg.ellipse(R[0], R[1], 8 * scaleFactor, 8 * scaleFactor);
  pg.stroke(120, 200, 255, 200);
  pg.line(L[0], L[1], PL[0], PL[1]);
  pg.line(R[0], R[1], PR[0], PR[1]);
  pg.stroke(255, 220, 120, 200);
  pg.line(PL[0], PL[1], J[0], J[1]);
  pg.line(PR[0], PR[1], S[0], S[1]);
  penDot(pg, S, scaleFactor);
}

/** Spirograph: fester Ring, rollendes Rad, Stiftloch. */
void drawGears(PGraphics pg, Drawing d, Spirograph s, double t, float scaleFactor) {
  double[] q = new double[2];
  s.penOnCanvas(t, q);
  double[] j = s.lastJoints.clone();
  float[] C = onCanvas(d, s, 0, 0, t);
  float[] P = mp(d, q, 0);
  tableCenter(pg, d, s, scaleFactor);
  float ringD = (float) (2 * s.ringTeeth * d.scale);
  pg.stroke(255, 255, 255, 120);
  pg.ellipse(C[0], C[1], ringD, ringD);
  float[] W = C;
  for (int k = 0; k < s.wheels(); k++) {
    W = onCanvas(d, s, j[2 * k + 2], j[2 * k + 3], t);
    float wd = (float) (2 * s.wheelTeeth[k] * d.scale);
    pg.stroke(120, 200, 255, k == s.wheels() - 1 ? 200 : 120);
    pg.ellipse(W[0], W[1], wd, wd);
  }
  pg.stroke(255, 220, 120, 200);
  pg.line(W[0], W[1], P[0], P[1]);
  penDot(pg, P, scaleFactor);
}

/** Epizykel: Kreisbahnen und Zeiger. */
void drawCircles(PGraphics pg, Drawing d, Epicycles e, double t, float scaleFactor) {
  double[] q = new double[2];
  e.penOnCanvas(t, q);
  double[] j = e.lastJoints.clone();
  tableCenter(pg, d, e, scaleFactor);
  for (int k = 0; k < e.count(); k++) {
    float[] A = onCanvas(d, e, j[2 * k], j[2 * k + 1], t);
    float[] B = onCanvas(d, e, j[2 * k + 2], j[2 * k + 3], t);
    float dia = (float) (2 * Math.abs(e.radius[k]) * d.scale);
    pg.stroke(255, 255, 255, 70);
    pg.ellipse(A[0], A[1], dia, dia);
    pg.stroke(120, 200, 255, 200);
    pg.line(A[0], A[1], B[0], B[1]);
  }
  penDot(pg, mp(d, q, 0), scaleFactor);
}

/** Maurer-Rose: die Rose r = sin(n·θ) als feine Linie, dazu der Stift. */
void drawRose(PGraphics pg, Drawing d, Maurer m, double t, float scaleFactor) {
  double[] q = new double[2], r = new double[2];
  m.penOnCanvas(t, q);
  tableCenter(pg, d, m, scaleFactor);
  pg.stroke(255, 255, 255, 90);
  pg.beginShape();
  int seg = 720 * (int) Math.max(1, Math.min(20, Math.round(m.rosePeriod / Math.PI)));
  for (int i = 0; i <= seg; i++) {
    m.rosePoint(m.rosePeriod * i / seg, r);
    float[] P = onCanvas(d, m, r[0], r[1], t);
    pg.vertex(P[0], P[1]);
  }
  pg.endShape();
  penDot(pg, mp(d, q, 0), scaleFactor);
}

/** Thomas-Attraktor: Raumachsen x, y, z (rot, grün, blau) im aktuellen Blick, dazu der Stift. */
void drawAxes(PGraphics pg, Drawing d, Thomas th, double t, float scaleFactor) {
  double[] q = new double[2], a = new double[2];
  th.penOnCanvas(t, q);
  tableCenter(pg, d, th, scaleFactor);
  double[] o = new double[2];
  th.project(th.cx, th.cy, th.cz, t, o);
  float[] O = onCanvas(d, th, o[0], o[1], t);
  int[] col = { color(255, 110, 110, 200), color(120, 230, 120, 200), color(120, 170, 255, 200) };
  for (int k = 0; k < 3; k++) {
    th.project(th.cx + (k == 0 ? 4 : 0), th.cy + (k == 1 ? 4 : 0), th.cz + (k == 2 ? 4 : 0), t, a);
    float[] A = onCanvas(d, th, a[0], a[1], t);
    pg.stroke(col[k]);
    pg.line(O[0], O[1], A[0], A[1]);
  }
  penDot(pg, mp(d, q, 0), scaleFactor);
}

/** Punkt der Mechanik über den Drehtisch auf den Bildschirm. */
float[] onCanvas(Drawing d, Generator gen, double x, double y, double t) {
  double[] o = new double[2];
  gen.toCanvas(x, y, t, o);
  return mp(d, o, 0);
}

/** Drehmitte als kleines Kreuz, sobald der Tisch dreht oder versetzt ist. */
void tableCenter(PGraphics pg, Drawing d, Generator gen, float scaleFactor) {
  if (gen.canvasRpm == 0 && gen.tableOffsetX == 0 && gen.tableOffsetY == 0) return;
  float[] c = mp(d, new double[] { 0, 0 }, 0);
  float r = 6 * scaleFactor;
  pg.stroke(255, 255, 255, 140);
  pg.line(c[0] - r, c[1], c[0] + r, c[1]);
  pg.line(c[0], c[1] - r, c[0], c[1] + r);
}

void penDot(PGraphics pg, float[] S, float scaleFactor) {
  pg.noStroke();
  pg.fill(255, 80, 80);
  pg.ellipse(S[0], S[1], 6 * scaleFactor, 6 * scaleFactor);
  pg.noFill();
}

float[] mp(Drawing d, double[] p, double a) {
  double c = Math.cos(a), s = Math.sin(a);
  double x = p[0] * c - p[1] * s, y = p[0] * s + p[1] * c;
  return new float[] { (float) d.px(x), (float) d.py(y) };
}

void drawStatus() {
  fill(20);
  noStroke();
  rect(0, height - 26, PANEL_W, 26);
  fill(220);
  textSize(12);
  textAlign(LEFT, CENTER);
  String s = statusText;
  if (millis() > statusUntil) s = "";
  if (exporter.running) s = exporter.status;
  if (videoJob != null) s = videoJob.status;
  text(s, 10, height - 13);

  double p = -1;
  if (exporter.running) p = exporter.progress;
  else if (videoJob != null) p = videoJob.progress();
  else if (preview != null && !preview.isDone()) p = preview.progress();
  if (p >= 0) {
    noFill();
    stroke(120);
    rect(10, height - 40, PANEL_W - 20, 8);
    noStroke();
    fill(exporter.running || videoJob != null ? color(255, 160, 60) : color(90, 180, 255));
    rect(10, height - 40, (float) ((PANEL_W - 20) * p), 8);
  }
}

void showStatus(String s) {
  statusText = s;
  statusUntil = millis() + 8000;
  println(s);
}

void setInfo(String s) {
  Textlabel l = (Textlabel) cp5.getController("info");
  if (l != null) l.setText(s);
}

// ------------------------------------------------------------------ Parameter

void setParams(Params p) {
  params = p;
  syncUI();
  markDirty();
  galleryImg = null;
  loadGallery();
}

/** Galeriebild des Presets (Original von htmlspirograph.com) zum Abgleich laden. */
void loadGallery() {
  if (!showGallery || galleryImg != null || params == null || !params.json.hasKey("source")) return;
  String gal = params.json.getJSONObject("source").getString("galleryImage", null);
  if (gal != null) galleryImg = requestImage(gal);
}

void markDirty() {
  dirty = true;
  dirtyAt = millis();
}

void loadPreset(String name) {
  try {
    setParams(lib.loadPreset(name));
    showStatus("Preset " + name + " geladen");
  } catch (Exception e) {
    showStatus("Preset nicht ladbar: " + e.getMessage());
  }
}

void fileSelected(File f) {
  if (f == null) return;
  try {
    setParams(lib.loadFile(f));
    showStatus("Geladen: " + f.getName());
  } catch (Exception e) {
    showStatus("Laden fehlgeschlagen: " + e.getMessage());
  }
}

void importFromClipboard() {
  try {
    String s = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
    setParams(Library.fromHash(s, "import"));
    showStatus("htmlspirograph-URL übernommen");
  } catch (Exception e) {
    showStatus("Keine gültige URL in der Zwischenablage: " + e.getMessage());
  }
}

// ------------------------------------------------------------------ Export

File imagesDir() {
  return new File(sketchPath("images"));
}

void startExport() {
  if (exporter.running || videoJob != null) return;
  final Params p = params.copy();
  new Thread(new Runnable() {
    public void run() {
      try {
        exporter.exportAll(p, lib, imagesDir(), true, true);
        showStatus("Gespeichert in images/: " + exporter.lastStem + " (.png .svg .json)");
      } catch (Throwable e) {
        showStatus("Export fehlgeschlagen: " + e);
        e.printStackTrace();
      }
    }
  }).start();
}

void startVideo() {
  if (exporter.running || videoJob != null) return;
  try {
    videoJob = new VideoJob(params.copy());
  } catch (Exception e) {
    showStatus("Video nicht startbar: " + e.getMessage());
    videoJob = null;
  }
}

/** MP4 des Zeichenvorgangs (Konzept 6.4), Frame für Frame in draw(). */
class VideoJob {
  final Params p;
  final Generator m;
  final Analysis a;
  final Drawing d;
  final PGraphics pg;
  final VideoExport ve;
  final int frames, holdFrames;
  final boolean showArms;
  final String stem;
  int frame = 0;
  boolean done = false;
  String status = "Video wird erstellt";

  VideoJob(Params params) throws IOException {
    p = params;
    Palette pal = lib.resolvePalette(p);
    Library.embedPalette(p, pal);
    m = CoreJson.generator(p.machine());
    a = Analysis.of(m, p.render().getDouble("maxMinutes", 5000));
    int size = p.video().getInt("sizePx", 1080);
    int fps = p.video().getInt("fps", 30);
    frames = max(1, (int) Math.round(p.video().getDouble("durationSec", 30) * fps));
    holdFrames = (int) Math.round(p.video().getDouble("holdSec", 3) * fps);
    showArms = p.video().getBoolean("showMachine", false);
    d = new Drawing(p, m, a, pal, size);
    pg = createGraphics(size, size);
    File dir = imagesDir();
    dir.mkdirs();
    stem = Exporter.makeStem(dir, p.name());
    // Sidecar-JSON gleichen Stamms
    JSONObject side = JSONObject.parse(p.toJSONString());
    JSONObject info = new JSONObject();
    info.setString("kind", "video");
    info.setInt("widthPx", size);
    info.setInt("heightPx", size);
    info.setInt("fps", fps);
    info.setString("software", Params.SOFTWARE);
    side.setJSONObject("exportInfo", info);
    saveJSONObject(side, new File(dir, stem + ".json").getAbsolutePath());
    ve = new VideoExport(Harmonograph.this, new File(dir, stem + ".mp4").getAbsolutePath(), pg);
    ve.setFrameRate(fps);
    ve.setQuality(18, 0);
    ve.startMovie();
  }

  double progress() { return (double) frame / (frames + holdFrames); }

  /** Rendert Frames, bis das Zeitbudget (ms) aufgebraucht ist. */
  void run(int budgetMs) {
    int t0 = millis();
    while (!done && millis() - t0 < budgetMs) {
      if (frame < frames) {
        double tTarget = a.period * (frame + 1) / frames;
        d.stepUntil(tTarget);
        writeFrame(showArms);
      } else if (frame < frames + holdFrames) {
        if (frame == frames) d.step(Long.MAX_VALUE); // Rest sicher fertig zeichnen
        writeFrame(false);
      } else {
        ve.endMovie();
        done = true;
        showStatus("Video gespeichert: images/" + stem + ".mp4");
        return;
      }
      frame++;
      status = "Video: Frame " + frame + " / " + (frames + holdFrames);
    }
  }

  void writeFrame(boolean arms) {
    pg.beginDraw();
    pg.loadPixels();
    d.raster.toARGB(pg.pixels);
    pg.updatePixels();
    if (arms) drawMachine(pg, d, m, d.currentT(), pg.width / 1000f);
    pg.endDraw();
    ve.saveFrame();
  }
}

// ------------------------------------------------------------------ Bedienung

void buildUI() {
  updatingUI = true;
  cp5 = new ControlP5(this);
  cp5.setFont(createFont("SansSerif", 11), 11);
  cp5.setColorBackground(color(60));
  cp5.setColorForeground(color(90, 150, 220));
  cp5.setColorActive(color(120, 190, 255));

  int x = 10, y = 96, w = 230, h = 13, dy = 17;

  toggleRow(new String[] { "ui.favorite" }, new String[] { "Favorit (F)" }, 205, 65);

  y = section("Maschine", x, y);
  int modeY = y;
  y += 24;
  // Drehtisch: in allen Modi (beim Harmonographen die drehende Zeichenfläche des Originals)
  y = slider("machine.canvasRotationRpm", "Drehtisch RPM", -20, 20, x, y, w, h) + dy;
  int y0 = y, yMax = y;
  buildMode = Generator.HARMONOGRAPH;
  y = slider("machine.base.offsetX", "Basis X", -1500, 1500, x, y, w, h) + dy;
  y = slider("machine.base.offsetY", "Basis Y", -1500, 1500, x, y, w, h) + dy;
  y = slider("machine.base.handDistance", "Handabstand", 0, 2500, x, y, w, h) + dy;
  y = slider("machine.leftHand.speedRpm", "Links RPM", -20, 20, x, y, w, h) + dy;
  y = slider("machine.leftHand.arm1Length", "Links Arm 1", 0, 800, x, y, w, h) + dy;
  y = slider("machine.leftHand.arm2Length", "Links Arm 2", 0, 2000, x, y, w, h) + dy;
  y = slider("machine.leftHand.offsetAngleDeg", "Links Winkel °", 0, 360, x, y, w, h) + dy;
  y = slider("machine.rightHand.speedRpm", "Rechts RPM", -20, 20, x, y, w, h) + dy;
  y = slider("machine.rightHand.arm1Length", "Rechts Arm 1", 0, 800, x, y, w, h) + dy;
  y = slider("machine.rightHand.arm2Length", "Rechts Arm 2", 0, 2000, x, y, w, h) + dy;
  y = slider("machine.rightHand.arm2Extension", "Rechts Verlängerung", -500, 800, x, y, w, h) + dy;
  yMax = max(yMax, y);

  y = y0;
  buildMode = Generator.SPIROGRAPH;
  y = intSlider("machine.spirograph.ringTeeth", "Ring R (Zähne)", 10, 200, x, y, w, h) + dy;
  y = intSlider("ui.spiro.count", "Anzahl Räder", 1, 4, x, y, w, h) + dy;
  y = intSlider("ui.spiro.index", "Bearbeite Rad Nr.", 1, 4, x, y, w, h) + dy;
  y = toggleRow(new String[] { "ui.spiro.epi" }, new String[] { "Rad rollt außen (Epitrochoide)" }, x, y) + 4;
  y = intSlider("ui.spiro.teeth", "Rad r (Zähne)", 4, 150, x, y, w, h) + dy;
  y = slider("ui.spiro.speedRpm", "Tempo RPM (Umlauf)", -5, 5, x, y, w, h) + dy;
  y = slider("machine.spirograph.penDistance", "Stiftabstand d (letztes Rad)", 0, 200, x, y, w, h) + dy;
  cp5.addTextlabel("spiroList").setPosition(x - 4, y).setColorValue(color(170)).setText("");
  controlMode.put("spiroList", Generator.SPIROGRAPH);
  y += 16;
  int ySpiro = y;

  y = y0;
  buildMode = Generator.EPICYCLES;
  // Bereiche passen sich der Anzahl an (syncUI): immer Platz für 4 weitere Kreise
  y = intSlider("ui.epi.count", "Anzahl Kreise", 1, 8, x, y, w, h) + dy;
  y = intSlider("ui.epi.index", "Bearbeite Kreis Nr.", 1, 8, x, y, w, h) + dy;
  y = slider("ui.epi.radius", "Radius", 0, 400, x, y, w, h) + dy;
  y = slider("ui.epi.rpm", "Frequenz (RPM)", -20, 20, x, y, w, h) + dy;
  y = slider("ui.epi.phaseDeg", "Phase °", 0, 360, x, y, w, h) + dy;
  cp5.addTextlabel("epiList").setPosition(x - 4, y).setColorValue(color(170)).setText("");
  controlMode.put("epiList", Generator.EPICYCLES);
  y += 16;
  y = max(y, ySpiro);
  int yEpi = y;

  y = y0;
  buildMode = Generator.MAURER;
  y = intSlider("machine.maurer.n", "Blätter n (Rose sin(n·θ))", 1, 20, x, y, w, h) + dy;
  y = intSlider("machine.maurer.d", "Winkelschritt d (°)", 1, 359, x, y, w, h) + dy;
  y = slider("machine.maurer.speedRpm", "Tempo (Durchläufe/min)", -5, 5, x, y, w, h) + dy;
  y = toggleRow(new String[] { "machine.maurer.showRose" }, new String[] { "Rose mitzeichnen" }, x, y) + 4;
  cp5.addTextlabel("maurerInfo").setPosition(x - 4, y).setColorValue(color(170)).setText("");
  controlMode.put("maurerInfo", Generator.MAURER);
  y += 16;
  int yMaurer = y;

  y = y0;
  buildMode = Generator.THOMAS;
  y = slider("machine.thomas.b", "Dämpfung b", 0.05f, 0.35f, x, y, w, h) + dy;
  y = slider("machine.thomas.duration", "Länge (Zeiteinheiten)", 100, 10000, x, y, w, h) + dy;
  y = slider("machine.thomas.speed", "Tempo (Einheiten/min)", 1, 500, x, y, w, h) + dy;
  y = slider("machine.thomas.azimuthDeg", "Blick: Azimut °", 0, 360, x, y, w, h) + dy;
  y = slider("machine.thomas.elevationDeg", "Blick: Höhe °", -90, 90, x, y, w, h) + dy;
  y = slider("machine.thomas.rollDeg", "Blick: Rollen °", 0, 360, x, y, w, h) + dy;
  y = slider("machine.thomas.spinRpm", "Blick dreht (RPM)", -1, 1, x, y, w, h) + dy;
  y = slider("machine.thomas.scale", "Maßstab", 10, 150, x, y, w, h) + dy;
  y = max(y, yMaurer);
  y = max(y, yEpi);
  // Lage der Mechanik zur Drehmitte (beim Harmonographen übernimmt das die Basis)
  buildMode = Generator.SPIROGRAPH + "," + Generator.EPICYCLES + "," + Generator.MAURER + "," + Generator.THOMAS;
  y = slider("machine.table.offsetX", "Tisch-Versatz X", -300, 300, x, y, w, h) + dy;
  y = slider("machine.table.offsetY", "Tisch-Versatz Y", -300, 300, x, y, w, h) + dy;
  yMax = max(yMax, y);
  buildMode = null;
  y = yMax;

  y = section("Stift und Farbe", x, y + 4);
  int variantY = y;
  y += 24;
  y = slider("pen.alpha", "Deckkraft", 0, 1, x, y, w, h) + dy;
  y = slider("pen.strokeWidthRel", "Strichstärke (‰ der Kante)", 0.05f, 5, x, y, w, h) + dy;
  sliderDefs.get(nameOf("pen.strokeWidthRel"))[4] = "1000";
  y = slider("pen.palette.cycles", "Farbzyklen", 0, 100, x, y, w, h) + dy;
  y = slider("pen.palette.phase", "Farbphase", 0, 1, x, y, w, h) + dy;
  y = toggleRow(new String[] { "pen.palette.mirror", "export.background", "render.cutOutsidePixels" },
    new String[] { "Spiegeln", "Weißer Grund", "Rund schneiden" }, x, y) + 4;

  y = section("Ablauf", x, y + 4);
  y = slider("render.zoom", "Zoom", 0.2f, 5, x, y, w, h) + dy;
  y = slider("render.acceleration", "Beschleunigung (live)", 1, 5000, x, y, w, h) + dy;
  y = slider("render.maxMinutes", "Max. Laufzeit (min)", 1, 20000, x, y, w, h) + dy;
  y = toggleRow(new String[] { "render.live", "ui.machine", "ui.gallery" },
    new String[] { "Live", "Maschine", "Galeriebild" }, x, y) + 4;

  y = section("Export", x, y + 4);
  y = slider("export.sizeCm", "Kante (cm)", 5, 59.4f, x, y, w, h) + dy;
  y = slider("export.dpi", "dpi", 72, 600, x, y, w, h) + dy;
  y = slider("export.marginRel", "Rand (rel.)", 0, 0.3f, x, y, w, h) + dy;
  y = slider("video.durationSec", "Video Dauer (s)", 3, 120, x, y, w, h) + dy;
  y = toggleRow(new String[] { "video.showMachine", "export.svgMono" }, new String[] { "Arme im Video", "SVG Mono" }, x, y) + 6;

  int bw = 92;
  button("btnRedraw", "Neu zeichnen", x, y, bw);
  button("btnLoad", "Laden …", x + bw + 4, y, bw);
  button("btnUrl", "URL einfügen", x + 2 * (bw + 4), y, bw);
  button("btnVideo", "Video (MP4)", x + 3 * (bw + 4), y, bw);
  y += 24;
  button("btnSave", "Speichern: PNG 16 Bit + SVG + JSON", x, y, 3 * bw + 8);
  button("btnRandom", "Zufall (Z)", x + 3 * (bw + 4), y, bw);
  y += 26;

  cp5.addTextlabel("info").setPosition(x - 4, y).setColorValue(color(170)).setText("");

  // Auswahllisten zuletzt, damit sie aufgeklappt über den Reglern liegen
  list("lstPreset", "Preset", lib.presetNames(), 10, 10, 185);
  list("lstPalette", "Palette", lib.paletteNames(), 205, 10, 185);
  list("lstMapping", "Farbe nach", Arrays.asList(Palette.MAPPINGS), 10, 36, 185);
  list("lstBlend", "Mischung", Arrays.asList(Params.BLEND_MODES), 205, 36, 185);
  list("lstFavorite", "Favoriten (" + favs.files().size() + ")", favoriteLabels(), 10, 62, 185);
  list("lstMode", "Modus", Arrays.asList(MODE_LABELS), x, modeY, w);
  list("lstVariant", "Farbvariante", Arrays.asList(VARIANT_LABELS), x, variantY, w);
  ((ScrollableList) cp5.getController("lstMode")).setHeight(118);

  updatingUI = false;
}

int section(String title, int x, int y) {
  cp5.addTextlabel("sec_" + title).setText(title.toUpperCase()).setPosition(x - 4, y).setColorValue(color(150, 190, 255));
  return y + 16;
}

String nameOf(String path) {
  return "s_" + path.replace('.', '_');
}

int slider(String path, String label, float min, float max, int x, int y, int w, int h) {
  String name = nameOf(path);
  sliderDefs.put(name, new String[] { path, label, str(min), str(max), "1", "" });
  if (buildMode != null) controlMode.put(name, buildMode);
  cp5.addSlider(name).setPosition(x, y).setSize(w, h).setRange(min, max)
    .setCaptionLabel(label).setDecimalPrecision(max - min < 0.1f ? 5 : 3);
  return y;
}

/** Regler für ganze Zahlen (Zähne, Anzahl): Wert wird gerundet. */
int intSlider(String path, String label, float min, float max, int x, int y, int w, int h) {
  slider(path, label, min, max, x, y, w, h);
  sliderDefs.get(nameOf(path))[5] = "int";
  ((Slider) cp5.getController(nameOf(path))).setDecimalPrecision(0);
  return y;
}

/** Index der Farbvariante in pen.palette.variant (0 = Original). */
int variantIndex() {
  String v = params.pen().getJSONObject("palette").getString("variant", "original");
  int i = Arrays.asList(Palette.VARIANTS).indexOf(v);
  return max(0, i);
}

/** Zahl kurz und ohne überflüssige Nullen, z. B. 6, -4, 1.5. */
String fmt(double v) {
  String t = String.format(Locale.ROOT, "%.3f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
  return t.equals("-0") ? "0" : t;
}

String modeLabel(String mode) {
  for (int i = 0; i < Generator.MODES.length; i++) if (Generator.MODES[i].equals(mode)) return MODE_LABELS[i];
  return mode;
}

/** Gehört der Regler zum Modus? Regler ohne Zuordnung gelten überall. */
boolean inMode(String name, String mode) {
  String m = controlMode.get(name);
  return m == null || Arrays.asList(m.split(",")).contains(mode);
}

/** Nur die Regler des aktiven Modus zeigen. */
void updateModeVisibility() {
  String mode = params.mode();
  for (String name : controlMode.keySet()) {
    Controller c = cp5.getController(name);
    if (c != null) c.setVisible(inMode(name, mode));
  }
}

/** JSON-Pfad hinter einem Regler; Epizykel-Regler zeigen auf den gewählten Kreis. */
String resolvePath(String path) {
  if (path.startsWith("ui.epi.") && !path.equals("ui.epi.count") && !path.equals("ui.epi.index"))
    return "machine.epicycles.circles." + epiSel + "." + path.substring(7);
  if (path.startsWith("ui.spiro.") && !path.equals("ui.spiro.count") && !path.equals("ui.spiro.index"))
    return "machine.spirograph.wheels." + spiroSel + "." + path.substring(9);
  return path;
}

JSONArray epiCircles() {
  return params.machine().getJSONObject("epicycles").getJSONArray("circles");
}

JSONArray spiroWheels() {
  return params.machine().getJSONObject("spirograph").getJSONArray("wheels");
}

/** Anzahl der Räder ändern; ein neues Rad rollt innen im letzten und hat etwa halb so viele Zähne. */
void setSpiroCount(int n) {
  JSONArray c = spiroWheels();
  n = constrain(n, 1, Modes.SPIRO_MAX_WHEELS);
  while (c.size() > n) c.remove(c.size() - 1);
  while (c.size() < n) {
    double t = c.getJSONObject(c.size() - 1).getDouble("teeth", 36);
    c.append(Params.wheel(Math.max(4, Math.round(t * 0.45)), false, 1));
  }
  spiroSel = min(spiroSel, n - 1);
}

/** Anzahl der Epizykel-Kreise ändern; neue Kreise kleiner und schneller als der letzte. */
void setEpiCount(int n) {
  JSONArray c = epiCircles();
  n = constrain(n, 1, Modes.EPI_MAX_CIRCLES);  // Schutzgrenze 256, praktisch frei
  while (c.size() > n) c.remove(c.size() - 1);
  while (c.size() < n) {
    JSONObject last = c.getJSONObject(c.size() - 1);
    double r = Math.max(1, Math.round(last.getDouble("radius", 100) * 0.5));
    double f = last.getDouble("rpm", 1);
    c.append(Params.circle(r, f >= 0 ? -(Math.abs(f) + 3) : Math.abs(f) + 3, 0));
  }
  epiSel = min(epiSel, n - 1);
}

/** Moduswechsel: aktuelle Maschine (mit Name und Herkunft) merken, gemerkte oder Standardwerte des neuen Modus laden. */
void setMode(String mode) {
  String cur = params.mode();
  if (cur.equals(mode)) return;
  JSONObject all = JSONObject.parse(params.json.toString()), keep = new JSONObject();
  for (String k : new String[] { "machine", "name", "source", "unmapped" })
    if (all.hasKey(k)) keep.put(k, all.get(k));
  machineStash.put(cur, keep);
  params.json.remove("source");
  params.json.remove("unmapped");
  JSONObject old = machineStash.get(mode);
  if (old != null) {
    old = JSONObject.parse(old.toString()); // Kopie: der Speicher bleibt unverändert
    for (Object k : old.keys()) params.json.put((String) k, old.get((String) k));
  } else {
    JSONObject m = new JSONObject();
    if (!mode.equals(Generator.HARMONOGRAPH)) m.setString("mode", mode);
    params.json.setJSONObject("machine", m);
    params.setName(mode);
  }
  params.normalize();
  epiSel = 0;
  spiroSel = 0;
  galleryImg = null;
  syncUI();
  markDirty();
  showStatus("Modus: " + modeLabel(mode));
}

int toggleRow(String[] paths, String[] labels, int x, int y) {
  for (int i = 0; i < paths.length; i++) {
    String name = "t_" + paths[i].replace('.', '_');
    toggleDefs.put(name, paths[i]);
    Toggle t = cp5.addToggle(name).setPosition(x + i * 128, y).setSize(14, 14).setCaptionLabel(labels[i]);
    t.getCaptionLabel().align(ControlP5.RIGHT_OUTSIDE, ControlP5.CENTER).setPaddingX(6);
    if (buildMode != null) controlMode.put(name, buildMode);
  }
  return y + 18;
}

void button(String name, String label, int x, int y, int w) {
  cp5.addButton(name).setPosition(x, y).setSize(w, 20).setCaptionLabel(label);
}

void list(String name, String label, List<String> items, int x, int y, int w) {
  cp5.addScrollableList(name).setPosition(x, y).setSize(w, 220).setBarHeight(20).setItemHeight(18)
    .setCaptionLabel(label).addItems(items).setType(ScrollableList.DROPDOWN).close();
}

/** Regler und Schalter auf die aktuellen Parameter setzen, ohne Ereignisse auszulösen. */
void syncUI() {
  if (cp5 == null) return;
  updatingUI = true;
  Palette pal = lib.resolvePalette(params);
  String mode = params.mode();
  if (mode.equals(Generator.EPICYCLES)) epiSel = constrain(epiSel, 0, epiCircles().size() - 1);
  if (mode.equals(Generator.SPIROGRAPH)) spiroSel = constrain(spiroSel, 0, spiroWheels().size() - 1);
  for (Map.Entry<String, String[]> e : sliderDefs.entrySet()) {
    if (!inMode(e.getKey(), mode)) continue;
    String path = e.getValue()[0];
    double v;
    if (path.equals("ui.epi.count")) v = epiCircles().size();
    else if (path.equals("ui.epi.index")) v = epiSel + 1;
    else if (path.startsWith("ui.epi.")) v = params.get(resolvePath(path));
    else if (path.equals("ui.spiro.count")) v = spiroWheels().size();
    else if (path.equals("ui.spiro.index")) v = spiroSel + 1;
    else if (path.startsWith("ui.spiro.")) v = params.get(resolvePath(path));
    else if (path.equals("pen.palette.cycles")) v = pal.cycles;
    else if (path.equals("pen.palette.phase")) v = pal.phase;
    else v = params.get(path);
    v *= Double.parseDouble(e.getValue()[4]);
    Slider s = (Slider) cp5.getController(e.getKey());
    float lo = parseFloat(e.getValue()[2]), hi = parseFloat(e.getValue()[3]);
    // Werte außerhalb des Bereichs nicht abschneiden: Bereich erweitern
    s.setRange(min(lo, (float) v), max(hi, (float) v));
    s.setValue((float) v);
  }
  for (Map.Entry<String, String> e : toggleDefs.entrySet()) {
    if (!inMode(e.getKey(), mode)) continue;
    Toggle t = (Toggle) cp5.getController(e.getKey());
    t.setValue(toggleState(e.getValue(), pal) ? 1 : 0);
  }
  ScrollableList lp = (ScrollableList) cp5.getController("lstPalette");
  lp.setCaptionLabel("Palette: " + pal.name);
  ((ScrollableList) cp5.getController("lstMapping")).setCaptionLabel("Farbe nach: " + pal.mapping);
  ((ScrollableList) cp5.getController("lstBlend")).setCaptionLabel("Mischung: " + params.blendMode());
  ((ScrollableList) cp5.getController("lstPreset")).setCaptionLabel("Preset: " + params.name());
  ((ScrollableList) cp5.getController("lstMode")).setCaptionLabel("Modus: " + modeLabel(mode));
  ((ScrollableList) cp5.getController("lstVariant")).setCaptionLabel("Farbvariante: " + VARIANT_LABELS[variantIndex()]);
  if (mode.equals(Generator.SPIROGRAPH)) {
    JSONArray wl = spiroWheels();
    int n = wl.size();
    ((Slider) cp5.getController(nameOf("ui.spiro.count"))).setRange(1, max(4, n + 2));
    ((Slider) cp5.getController(nameOf("ui.spiro.count"))).setValue(n);
    ((Slider) cp5.getController(nameOf("ui.spiro.index"))).setRange(1, max(2, n));
    ((Slider) cp5.getController(nameOf("ui.spiro.index"))).setValue(spiroSel + 1);
    StringBuilder sb = new StringBuilder("Ring " + fmt(params.get("machine.spirograph.ringTeeth")));
    for (int i = 0; i < n; i++) {
      JSONObject k = wl.getJSONObject(i);
      String t = ("epi".equals(k.getString("type", "hypo")) ? " außen " : " innen ") + fmt(k.getDouble("teeth", 0));
      sb.append(i == spiroSel ? " [" + t.trim() + "]" : t);
    }
    ((Textlabel) cp5.getController("spiroList")).setText(sb.toString());
  }
  if (mode.equals(Generator.EPICYCLES)) {
    int n = epiCircles().size();
    ((Slider) cp5.getController(nameOf("ui.epi.count"))).setRange(1, max(8, n + 4));
    ((Slider) cp5.getController(nameOf("ui.epi.count"))).setValue(n);
    ((Slider) cp5.getController(nameOf("ui.epi.index"))).setRange(1, max(2, n));
    ((Slider) cp5.getController(nameOf("ui.epi.index"))).setValue(epiSel + 1);
  }
  if (mode.equals(Generator.EPICYCLES)) {
    StringBuilder sb = new StringBuilder();
    JSONArray c = epiCircles();
    // bei vielen Kreisen nur ein Fenster um den gewählten zeigen
    int from = max(0, min(epiSel - 5, c.size() - 12)), to = min(c.size(), from + 12);
    if (from > 0) sb.append("…  ");
    for (int i = from; i < to; i++) {
      JSONObject k = c.getJSONObject(i);
      sb.append(i == epiSel ? "[" : "").append(fmt(k.getDouble("rpm", 0)))
        .append(i == epiSel ? "]" : "").append(i < to - 1 ? "  " : "");
    }
    if (to < c.size()) sb.append("  …");
    ((Textlabel) cp5.getController("epiList")).setText("Frequenzen: " + sb);
  }
  if (mode.equals(Generator.MAURER)) {
    Generator gm = CoreJson.generator(params.machine());
    if (gm instanceof Maurer) ((Textlabel) cp5.getController("maurerInfo"))
      .setText(((Maurer) gm).steps + " Linien bis die Figur sich schließt");
  }
  updateModeVisibility();
  updatingUI = false;
}

boolean toggleState(String path, Palette pal) {
  if (path.equals("ui.machine")) return showMachine;
  if (path.equals("ui.gallery")) return showGallery;
  if (path.equals("ui.favorite")) return favs.contains(params, pal);
  if (path.equals("export.background")) return !params.blackBackground();
  if (path.equals("pen.palette.mirror")) return pal.mirror;
  if (path.equals("machine.maurer.showRose")) return params.machine().getJSONObject("maurer").getBoolean("showRose", false);
  if (path.equals("ui.spiro.epi")) return "epi".equals(spiroWheels().getJSONObject(spiroSel).getString("type", "hypo"));
  String[] k = path.split("\\.");
  return params.json.getJSONObject(k[0]).getBoolean(k[1], false);
}

void controlEvent(ControlEvent ev) {
  if (updatingUI || params == null) return;
  String name = ev.getName();
  float v = ev.getValue();

  if (sliderDefs.containsKey(name)) {
    String path = sliderDefs.get(name)[0];
    v /= parseFloat(sliderDefs.get(name)[4]);
    if (sliderDefs.get(name)[5].equals("int")) v = Math.round(v);
    if (path.equals("ui.spiro.count")) { setSpiroCount((int) v); syncUI(); markDirty(); return; }
    if (path.equals("ui.spiro.index")) { spiroSel = constrain((int) v - 1, 0, spiroWheels().size() - 1); syncUI(); return; }
    if (path.startsWith("ui.spiro.")) { params.set(resolvePath(path), v); syncUI(); markDirty(); return; }
    if (path.equals("ui.epi.count")) { setEpiCount((int) v); syncUI(); markDirty(); return; }
    if (path.equals("ui.epi.index")) { epiSel = constrain((int) v - 1, 0, epiCircles().size() - 1); syncUI(); return; }
    if (path.startsWith("ui.epi.")) {
      params.set(resolvePath(path), v);
      if (path.equals("ui.epi.rpm")) syncUI();
      markDirty();
      return;
    }
    params.set(path, v);
    if (path.startsWith("machine.maurer.")) syncUI(); // Linienzahl anzeigen
    if (!path.startsWith("export.") && !path.startsWith("video.") && !path.equals("render.acceleration")) markDirty();
    return;
  }
  if (toggleDefs.containsKey(name)) {
    String path = toggleDefs.get(name);
    boolean on = v > 0.5f;
    if (path.equals("ui.machine")) showMachine = on;
    else if (path.equals("ui.gallery")) { showGallery = on; loadGallery(); }
    else if (path.equals("ui.favorite")) setFavorite(on);
    else if (path.equals("export.background")) { params.export().setString("background", on ? "white" : "black"); markDirty(); }
    else if (path.equals("pen.palette.mirror")) { params.pen().getJSONObject("palette").setBoolean("mirror", on); markDirty(); }
    else if (path.equals("machine.maurer.showRose")) { params.machine().getJSONObject("maurer").setBoolean("showRose", on); markDirty(); }
    else if (path.equals("ui.spiro.epi")) { spiroWheels().getJSONObject(spiroSel).setString("type", on ? "epi" : "hypo"); syncUI(); markDirty(); }
    else {
      String[] k = path.split("\\.");
      params.json.getJSONObject(k[0]).setBoolean(k[1], on);
      if (!path.startsWith("video.") && !path.startsWith("export.")) markDirty();
    }
    return;
  }
  if (name.equals("lstMode")) {
    setMode(Generator.MODES[(int) v]);
  } else if (name.equals("lstPreset")) {
    loadPreset(lib.presetNames().get((int) v));
  } else if (name.equals("lstFavorite")) {
    List<File> fav = favs.files();
    if ((int) v < fav.size()) fileSelected(fav.get((int) v));
  } else if (name.equals("lstPalette")) {
    JSONObject pal = new JSONObject();
    pal.setString("ref", lib.paletteNames().get((int) v));
    // gewählte Farbvariante bleibt beim Palettenwechsel erhalten
    String variant = params.pen().getJSONObject("palette").getString("variant", null);
    if (variant != null) pal.setString("variant", variant);
    params.pen().setJSONObject("palette", pal);
    syncUI();
    markDirty();
  } else if (name.equals("lstVariant")) {
    JSONObject pal = params.pen().getJSONObject("palette");
    if ((int) v == 0) pal.remove("variant"); else pal.setString("variant", Palette.VARIANTS[(int) v]);
    syncUI();
    markDirty();
  } else if (name.equals("lstMapping")) {
    params.pen().getJSONObject("palette").setString("mapping", Palette.MAPPINGS[(int) v]);
    syncUI();
    markDirty();
  } else if (name.equals("lstBlend")) {
    params.pen().setString("blendMode", Params.BLEND_MODES[(int) v]);
    syncUI();
    markDirty();
  } else if (name.equals("btnRedraw")) {
    lib.reload();
    markDirty();
  } else if (name.equals("btnLoad")) {
    selectInput("Bild oder Parameter laden (PNG, SVG, JSON)", "fileSelected");
  } else if (name.equals("btnUrl")) {
    importFromClipboard();
  } else if (name.equals("btnSave")) {
    startExport();
  } else if (name.equals("btnVideo")) {
    startVideo();
  } else if (name.equals("btnRandom")) {
    randomize();
  }
}

void keyPressed() {
  switch (Character.toLowerCase(key)) {
    case 's': startExport(); break;
    case 'v': startVideo(); break;
    case 'r': markDirty(); break;
    case 'l': selectInput("Bild oder Parameter laden (PNG, SVG, JSON)", "fileSelected"); break;
    case 'u': importFromClipboard(); break;
    case 'm': showMachine = !showMachine; syncUI(); break;
    case 'o': showGallery = !showGallery; loadGallery(); syncUI(); break;
    case 'z': randomize(); break;
    case 'f': setFavorite(!favs.contains(params, lib.resolvePalette(params))); syncFavorite(); break;
  }
}

// ------------------------------------------------------------------ Favoriten

List<String> favoriteLabels() {
  List<String> r = new ArrayList<String>();
  for (File f : favs.files()) r.add(Favorites.label(f));
  return r;
}

/** Aktuellen Stand als Favorit speichern oder entfernen (Herz-Schalter, Taste F). */
void setFavorite(boolean on) {
  try {
    Palette pal = lib.resolvePalette(params);
    if (on) showStatus("Favorit gespeichert: " + favs.add(params, pal).getName());
    else if (favs.remove(params, pal) > 0) showStatus("Favorit entfernt");
  } catch (Exception e) {
    showStatus("Favorit nicht gespeichert: " + e.getMessage());
  }
  ScrollableList l = (ScrollableList) cp5.getController("lstFavorite");
  l.clear();
  l.addItems(favoriteLabels());
  l.setCaptionLabel("Favoriten (" + favs.files().size() + ")");
}

/** Herz-Schalter auf den aktuellen Stand setzen, ohne Ereignis auszulösen. */
void syncFavorite() {
  if (cp5 == null || params == null) return;
  boolean was = updatingUI;
  updatingUI = true;
  ((Toggle) cp5.getController("t_ui_favorite")).setValue(favs.contains(params, lib.resolvePalette(params)) ? 1 : 0);
  updatingUI = was;
}

/** Neue Zufallsmaschine im aktiven Modus (Harmonograph: Randomizer D des Originals); Stift und Export bleiben. */
void randomize() {
  String mode = params.mode();
  setParams(Randomizer.random(params, new java.util.Random()));
  showStatus(mode.equals(Generator.HARMONOGRAPH) ? "Zufallsmaschine (Randomizer D)" : "Zufall: " + modeLabel(mode));
}
