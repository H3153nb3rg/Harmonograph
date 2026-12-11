import com.hamoid.processing.videoExport.*;

import controlP5.*;
import harmonograph.core.*;

/**
 * Harmonograph
 *
 * Simulierte Zeichenmaschine mit zwei Armen und drehender Zeichenfläche
 * (Prinzip von htmlspirograph.com), mit Farbpaletten, 16-Bit-PNG mit 360 dpi,
 * SVG, MP4 des Zeichenvorgangs und eingebetteten Parametern.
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
Machine machine;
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
  if (names.size() > 0) loadPreset(names.get(names.size() - 1));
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
    machine = CoreJson.machine(params.machine());
    analysis = Analysis.of(machine, params.render().getDouble("maxMinutes", 5000));
    palette = lib.resolvePalette(params);
    preview = new Drawing(params, machine, analysis, palette, previewSize);
    if (previewImg == null) previewImg = createImage(previewSize, previewSize, RGB);
    previewImg.loadPixels();
    preview.raster.toARGB(previewImg.pixels);
    previewImg.updatePixels();
    String info = String.format(Locale.ROOT, "Periode %.2f min%s", analysis.period, analysis.truncated ? " (gekürzt)" : "");
    if (analysis.gaps > 0) info += ", " + analysis.gaps + "× mechanisch unmöglich (Stift abgehoben)";
    setInfo(info);
    syncFavorite();
  } catch (Exception e) {
    showStatus("Fehler: " + e.getMessage());
    e.printStackTrace();
  }
}

/** Arme der Maschine in Koordinaten der Zeichenfläche einzeichnen. */
void drawMachine(PGraphics pg, Drawing d, Machine m, double t, float scaleFactor) {
  double[] tmp = new double[2];
  m.penOnCanvas(t, tmp);
  double a = m.lastCanvasAngle;
  float ox = pg == g ? previewX : 0, oy = pg == g ? previewY : 0;
  float[] L = mp(d, m.lastL, a), R = mp(d, m.lastR, a), PL = mp(d, m.lastPL, a), PR = mp(d, m.lastPR, a);
  float[] J = mp(d, m.lastJ, a), S = mp(d, m.lastS, a);
  pg.pushStyle();
  pg.pushMatrix();
  pg.translate(ox, oy);
  pg.strokeWeight(1.5f * scaleFactor);
  pg.stroke(255, 255, 255, 160);
  pg.noFill();
  pg.ellipse(L[0], L[1], 8 * scaleFactor, 8 * scaleFactor);
  pg.ellipse(R[0], R[1], 8 * scaleFactor, 8 * scaleFactor);
  pg.stroke(120, 200, 255, 200);
  pg.line(L[0], L[1], PL[0], PL[1]);
  pg.line(R[0], R[1], PR[0], PR[1]);
  pg.stroke(255, 220, 120, 200);
  pg.line(PL[0], PL[1], J[0], J[1]);
  pg.line(PR[0], PR[1], S[0], S[1]);
  pg.noStroke();
  pg.fill(255, 80, 80);
  pg.ellipse(S[0], S[1], 6 * scaleFactor, 6 * scaleFactor);
  pg.popMatrix();
  pg.popStyle();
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
  final Machine m;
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
    m = CoreJson.machine(p.machine());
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
  y = slider("machine.canvasRotationRpm", "Zeichenfläche RPM", -20, 20, x, y, w, h) + dy;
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

  y = section("Stift und Farbe", x, y + 4);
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
  button("btnRandom", "Zufall (D)", x + 3 * (bw + 4), y, bw);
  y += 26;

  cp5.addTextlabel("info").setPosition(x - 4, y).setColorValue(color(170)).setText("");

  // Auswahllisten zuletzt, damit sie aufgeklappt über den Reglern liegen
  list("lstPreset", "Preset", lib.presetNames(), 10, 10, 185);
  list("lstPalette", "Palette", lib.paletteNames(), 205, 10, 185);
  list("lstMapping", "Farbe nach", Arrays.asList(Palette.MAPPINGS), 10, 36, 185);
  list("lstBlend", "Mischung", Arrays.asList(Params.BLEND_MODES), 205, 36, 185);
  list("lstFavorite", "Favoriten (" + favs.files().size() + ")", favoriteLabels(), 10, 62, 185);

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
  sliderDefs.put(name, new String[] { path, label, str(min), str(max), "1" });
  cp5.addSlider(name).setPosition(x, y).setSize(w, h).setRange(min, max)
    .setCaptionLabel(label).setDecimalPrecision(max - min < 0.1f ? 5 : 3);
  return y;
}

int toggleRow(String[] paths, String[] labels, int x, int y) {
  for (int i = 0; i < paths.length; i++) {
    String name = "t_" + paths[i].replace('.', '_');
    toggleDefs.put(name, paths[i]);
    Toggle t = cp5.addToggle(name).setPosition(x + i * 128, y).setSize(14, 14).setCaptionLabel(labels[i]);
    t.getCaptionLabel().align(ControlP5.RIGHT_OUTSIDE, ControlP5.CENTER).setPaddingX(6);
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
  for (Map.Entry<String, String[]> e : sliderDefs.entrySet()) {
    String path = e.getValue()[0];
    double v;
    if (path.equals("pen.palette.cycles")) v = pal.cycles;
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
    Toggle t = (Toggle) cp5.getController(e.getKey());
    t.setValue(toggleState(e.getValue(), pal) ? 1 : 0);
  }
  ScrollableList lp = (ScrollableList) cp5.getController("lstPalette");
  lp.setCaptionLabel("Palette: " + pal.name);
  ((ScrollableList) cp5.getController("lstMapping")).setCaptionLabel("Farbe nach: " + pal.mapping);
  ((ScrollableList) cp5.getController("lstBlend")).setCaptionLabel("Mischung: " + params.blendMode());
  ((ScrollableList) cp5.getController("lstPreset")).setCaptionLabel("Preset: " + params.name());
  updatingUI = false;
}

boolean toggleState(String path, Palette pal) {
  if (path.equals("ui.machine")) return showMachine;
  if (path.equals("ui.gallery")) return showGallery;
  if (path.equals("ui.favorite")) return favs.contains(params, pal);
  if (path.equals("export.background")) return !params.blackBackground();
  if (path.equals("pen.palette.mirror")) return pal.mirror;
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
    params.set(path, v);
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
    else {
      String[] k = path.split("\\.");
      params.json.getJSONObject(k[0]).setBoolean(k[1], on);
      if (!path.startsWith("video.") && !path.startsWith("export.")) markDirty();
    }
    return;
  }
  if (name.equals("lstPreset")) {
    loadPreset(lib.presetNames().get((int) v));
  } else if (name.equals("lstFavorite")) {
    List<File> fav = favs.files();
    if ((int) v < fav.size()) fileSelected(fav.get((int) v));
  } else if (name.equals("lstPalette")) {
    JSONObject pal = new JSONObject();
    pal.setString("ref", lib.paletteNames().get((int) v));
    params.pen().setJSONObject("palette", pal);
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

/** Neue Zufallsmaschine wie Randomizer D des Originals; Stift und Export bleiben. */
void randomize() {
  setParams(Randomizer.variantD(params, new java.util.Random()));
  showStatus("Zufallsmaschine (Randomizer D)");
}
