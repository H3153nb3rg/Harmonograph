import com.hamoid.processing.videoExport.*;

import harmonograph.core.*;

/**
 * Harmonograph
 *
 * Simulated drawing machine with two arms and a rotating drawing table
 * (the principle of htmlspirograph.com), with colour palettes, 16-bit PNG at
 * 360 dpi, SVG, MP4 of the drawing process and embedded parameters.
 * Further modes: Spirograph (hypo-/epitrochoids), Epicycles (Fourier circles),
 * Maurer rose (points of a rose r = sin(n·θ) at angle steps d, joined by straight
 * lines) and Thomas attractor (chaotic path in space, as a projection).
 *
 * Required library (Sketch > Import Library > Manage Libraries):
 *   - Video Export (hamoid), plus ffmpeg installed locally
 * The controls are drawn by Gui.java; ControlP5 is no longer needed.
 *
 * Keys: S save, V video, R redraw, L load, U URL from clipboard,
 *       M show machine, O overlay gallery image, F favourite on/off, Z random
 */

import java.io.*;
import java.util.*;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;

Gui gui;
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

// Sliders: name -> [JSON path, label, min, max, display factor, "int" for whole numbers]
final LinkedHashMap<String, String[]> sliderDefs = new LinkedHashMap<String, String[]>();
// Toggles: name -> JSON path
final LinkedHashMap<String, String> toggleDefs = new LinkedHashMap<String, String>();
// Controls that are only visible in some modes: name -> modes (comma separated)
final HashMap<String, String> controlMode = new HashMap<String, String>();
String buildMode = null;  // mode that new controls are assigned to while building the panel
int epiSel = 0;           // Epicycles: circle being edited (0-based)
int spiroSel = 0;         // Spirograph: wheel being edited (0-based)
// Machine values of the other modes used last, so switching there and back loses nothing
final HashMap<String, JSONObject> machineStash = new HashMap<String, JSONObject>();
final String[] MODE_LABELS = { "Harmonograph", "Spirograph", "Epicycles", "Maurer rose", "Thomas attractor" };
// Display names for Palette.VARIANTS (the stored ids stay as they are for file compatibility)
final String[] VARIANT_LABELS = { "Original", "Lighter", "Darker", "Pastel", "Analogous (+30°)", "Complementary", "Triadic (+120°)" };
final String[] MAPPING_LABELS = { "Path length", "Time", "Angle", "Radius", "Speed", "Curvature" };
final String[] BLEND_LABELS = { "Normal", "Add", "Multiply" };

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
  for (String n : names) if (start == null || n.startsWith("hs")) start = n; // last gallery preset
  if (start != null) loadPreset(start);
  else setParams(Params.defaults());
}

// ------------------------------------------------------------------ drawing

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
  // the controls are drawn afterwards by Gui (registered "draw" method)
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
    String info = String.format(Locale.ROOT, "Period %.2f min%s", analysis.period, analysis.truncated ? " (truncated)" : "");
    if (analysis.gaps > 0) info += ", " + analysis.gaps + "× mechanically impossible (pen lifted)";
    info = modeLabel(params.mode()) + " · " + info;
    setInfo(info);
    syncFavorite();
  } catch (Exception e) {
    showStatus("Error: " + e.getMessage());
    e.printStackTrace();
  }
}

/** Draw the mechanism (arms, gears or circles) in drawing-table coordinates. */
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

/** Harmonograph: hands, arms and pen. */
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

/** Spirograph: fixed ring, rolling wheels, pen hole. */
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

/** Epicycles: circular orbits and pointers. */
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

/** Maurer rose: the rose r = sin(n·θ) as a fine line, plus the pen. */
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

/** Thomas attractor: space axes x, y, z (red, green, blue) in the current view, plus the pen. */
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

/** Point of the mechanism, through the turntable, onto the screen. */
float[] onCanvas(Drawing d, Generator gen, double x, double y, double t) {
  double[] o = new double[2];
  gen.toCanvas(x, y, t, o);
  return mp(d, o, 0);
}

/** Centre of rotation as a small cross, once the table turns or is offset. */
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
  label("info").setText(s);
}

// ------------------------------------------------------------------ parameters

void setParams(Params p) {
  params = p;
  syncUI();
  markDirty();
  galleryImg = null;
  loadGallery();
}

/** Load the gallery image of the preset (original from htmlspirograph.com) for comparison. */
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
    showStatus("Preset " + name + " loaded");
  } catch (Exception e) {
    showStatus("Cannot load preset: " + e.getMessage());
  }
}

void fileSelected(File f) {
  if (f == null) return;
  try {
    setParams(lib.loadFile(f));
    showStatus("Loaded: " + f.getName());
  } catch (Exception e) {
    showStatus("Loading failed: " + e.getMessage());
  }
}

void importFromClipboard() {
  try {
    String s = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
    setParams(Library.fromHash(s, "import"));
    showStatus("htmlspirograph URL imported");
  } catch (Exception e) {
    showStatus("No valid URL in the clipboard: " + e.getMessage());
  }
}

// ------------------------------------------------------------------ export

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
        showStatus("Saved in images/: " + exporter.lastStem + " (.png .svg .json)");
      } catch (Throwable e) {
        showStatus("Export failed: " + e);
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
    showStatus("Cannot start video: " + e.getMessage());
    videoJob = null;
  }
}

/** MP4 of the drawing process (concept 6.4), frame by frame in draw(). */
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
  String status = "Creating video";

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
    // sidecar JSON with the same stem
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

  /** Render frames until the time budget (ms) is used up. */
  void run(int budgetMs) {
    int t0 = millis();
    while (!done && millis() - t0 < budgetMs) {
      if (frame < frames) {
        double tTarget = a.period * (frame + 1) / frames;
        d.stepUntil(tTarget);
        writeFrame(showArms);
      } else if (frame < frames + holdFrames) {
        if (frame == frames) d.step(Long.MAX_VALUE); // make sure the rest is drawn
        writeFrame(false);
      } else {
        ve.endMovie();
        done = true;
        showStatus("Video saved: images/" + stem + ".mp4");
        return;
      }
      frame++;
      status = "Video: frame " + frame + " / " + (frames + holdFrames);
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

// ------------------------------------------------------------------ controls

void buildUI() {
  updatingUI = true;
  gui = new Gui(this, new Gui.Listener() {
    public void guiEvent(Gui.Widget w) {
      controlEvent(w.name, w.getValue());
    }
  });

  int x = 10, y = 96, w = 230, h = 13, dy = 17;

  toggleRow(new String[] { "ui.favorite" }, new String[] { "Favourite (F)" }, 205, 65);

  y = section("Machine", x, y);
  int modeY = y;
  y += 24;
  // Turntable: in all modes (for the harmonograph this is the rotating drawing table of the original)
  y = slider("machine.canvasRotationRpm", "Turntable RPM", -20, 20, x, y, w, h) + dy;
  int y0 = y, yMax = y;
  buildMode = Generator.HARMONOGRAPH;
  y = slider("machine.base.offsetX", "Base X", -1500, 1500, x, y, w, h) + dy;
  y = slider("machine.base.offsetY", "Base Y", -1500, 1500, x, y, w, h) + dy;
  y = slider("machine.base.handDistance", "Hand distance", 0, 2500, x, y, w, h) + dy;
  y = slider("machine.leftHand.speedRpm", "Left RPM", -20, 20, x, y, w, h) + dy;
  y = slider("machine.leftHand.arm1Length", "Left arm 1", 0, 800, x, y, w, h) + dy;
  y = slider("machine.leftHand.arm2Length", "Left arm 2", 0, 2000, x, y, w, h) + dy;
  y = slider("machine.leftHand.offsetAngleDeg", "Left angle °", 0, 360, x, y, w, h) + dy;
  y = slider("machine.rightHand.speedRpm", "Right RPM", -20, 20, x, y, w, h) + dy;
  y = slider("machine.rightHand.arm1Length", "Right arm 1", 0, 800, x, y, w, h) + dy;
  y = slider("machine.rightHand.arm2Length", "Right arm 2", 0, 2000, x, y, w, h) + dy;
  y = slider("machine.rightHand.arm2Extension", "Right extension", -500, 800, x, y, w, h) + dy;
  yMax = max(yMax, y);

  y = y0;
  buildMode = Generator.SPIROGRAPH;
  y = intSlider("machine.spirograph.ringTeeth", "Ring R (teeth)", 10, 200, x, y, w, h) + dy;
  y = intSlider("ui.spiro.count", "Number of wheels", 1, 4, x, y, w, h) + dy;
  y = intSlider("ui.spiro.index", "Edit wheel no.", 1, 4, x, y, w, h) + dy;
  y = toggleRow(new String[] { "ui.spiro.epi" }, new String[] { "Wheel rolls outside (epitrochoid)" }, x, y) + 4;
  y = intSlider("ui.spiro.teeth", "Wheel r (teeth)", 4, 150, x, y, w, h) + dy;
  y = slider("ui.spiro.speedRpm", "Speed RPM (orbit)", -5, 5, x, y, w, h) + dy;
  y = slider("machine.spirograph.penDistance", "Pen distance d (last wheel)", 0, 200, x, y, w, h) + dy;
  infoLabel("spiroList", Generator.SPIROGRAPH, x, y);
  y += 16;
  int ySpiro = y;

  y = y0;
  buildMode = Generator.EPICYCLES;
  // ranges adapt to the count (syncUI): always room for 4 more circles
  y = intSlider("ui.epi.count", "Number of circles", 1, 8, x, y, w, h) + dy;
  y = intSlider("ui.epi.index", "Edit circle no.", 1, 8, x, y, w, h) + dy;
  y = slider("ui.epi.radius", "Radius", 0, 400, x, y, w, h) + dy;
  y = slider("ui.epi.rpm", "Frequency (RPM)", -20, 20, x, y, w, h) + dy;
  y = slider("ui.epi.phaseDeg", "Phase °", 0, 360, x, y, w, h) + dy;
  infoLabel("epiList", Generator.EPICYCLES, x, y);
  y += 16;
  y = max(y, ySpiro);
  int yEpi = y;

  y = y0;
  buildMode = Generator.MAURER;
  y = intSlider("machine.maurer.n", "Petals n (rose sin(n·θ))", 1, 20, x, y, w, h) + dy;
  y = intSlider("machine.maurer.d", "Angle step d (°)", 1, 359, x, y, w, h) + dy;
  y = slider("machine.maurer.speedRpm", "Speed (passes/min)", -5, 5, x, y, w, h) + dy;
  y = toggleRow(new String[] { "machine.maurer.showRose" }, new String[] { "Draw the rose too" }, x, y) + 4;
  infoLabel("maurerInfo", Generator.MAURER, x, y);
  y += 16;
  int yMaurer = y;

  y = y0;
  buildMode = Generator.THOMAS;
  y = slider("machine.thomas.b", "Damping b", 0.05f, 0.35f, x, y, w, h) + dy;
  y = slider("machine.thomas.duration", "Length (time units)", 100, 10000, x, y, w, h) + dy;
  y = slider("machine.thomas.speed", "Speed (units/min)", 1, 500, x, y, w, h) + dy;
  y = slider("machine.thomas.azimuthDeg", "View: azimuth °", 0, 360, x, y, w, h) + dy;
  y = slider("machine.thomas.elevationDeg", "View: elevation °", -90, 90, x, y, w, h) + dy;
  y = slider("machine.thomas.rollDeg", "View: roll °", 0, 360, x, y, w, h) + dy;
  y = slider("machine.thomas.spinRpm", "View spins (RPM)", -1, 1, x, y, w, h) + dy;
  y = slider("machine.thomas.scale", "Scale", 10, 150, x, y, w, h) + dy;
  y = max(y, yMaurer);
  y = max(y, yEpi);
  // position of the mechanism relative to the centre of rotation (the harmonograph uses its base for this)
  buildMode = Generator.SPIROGRAPH + "," + Generator.EPICYCLES + "," + Generator.MAURER + "," + Generator.THOMAS;
  y = slider("machine.table.offsetX", "Table offset X", -300, 300, x, y, w, h) + dy;
  y = slider("machine.table.offsetY", "Table offset Y", -300, 300, x, y, w, h) + dy;
  yMax = max(yMax, y);
  buildMode = null;
  y = yMax;

  y = section("Pen and colour", x, y + 4);
  int variantY = y;
  y += 24;
  y = slider("pen.alpha", "Opacity", 0, 1, x, y, w, h) + dy;
  y = slider("pen.strokeWidthRel", "Stroke width (‰ of edge)", 0.05f, 5, x, y, w, h) + dy;
  sliderDefs.get(nameOf("pen.strokeWidthRel"))[4] = "1000";
  y = slider("pen.palette.cycles", "Colour cycles", 0, 100, x, y, w, h) + dy;
  y = slider("pen.palette.phase", "Colour phase", 0, 1, x, y, w, h) + dy;
  y = toggleRow(new String[] { "pen.palette.mirror", "export.background", "render.cutOutsidePixels" },
    new String[] { "Mirror", "White background", "Round crop" }, x, y) + 4;

  y = section("Drawing", x, y + 4);
  y = slider("render.zoom", "Zoom", 0.2f, 5, x, y, w, h) + dy;
  y = slider("render.acceleration", "Acceleration (live)", 1, 5000, x, y, w, h) + dy;
  y = slider("render.maxMinutes", "Max. run time (min)", 1, 20000, x, y, w, h) + dy;
  y = toggleRow(new String[] { "render.live", "ui.machine", "ui.gallery" },
    new String[] { "Live", "Machine", "Gallery image" }, x, y) + 4;

  y = section("Export", x, y + 4);
  y = slider("export.sizeCm", "Edge (cm)", 5, 59.4f, x, y, w, h) + dy;
  y = slider("export.dpi", "dpi", 72, 600, x, y, w, h) + dy;
  y = slider("export.marginRel", "Margin (rel.)", 0, 0.3f, x, y, w, h) + dy;
  y = slider("video.durationSec", "Video length (s)", 3, 120, x, y, w, h) + dy;
  y = toggleRow(new String[] { "video.showMachine", "export.svgMono" }, new String[] { "Arms in video", "SVG mono" }, x, y) + 6;

  int bw = 92;
  gui.button("btnRedraw", "Redraw", x, y, bw);
  gui.button("btnLoad", "Load …", x + bw + 4, y, bw);
  gui.button("btnUrl", "Paste URL", x + 2 * (bw + 4), y, bw);
  gui.button("btnVideo", "Video (MP4)", x + 3 * (bw + 4), y, bw);
  y += 24;
  gui.button("btnSave", "Save: PNG 16 bit + SVG + JSON", x, y, 3 * bw + 8);
  gui.button("btnRandom", "Random (Z)", x + 3 * (bw + 4), y, bw);
  y += 26;

  gui.label("info", "", x - 4, y, color(170));

  // drop-down lists last: an open list is drawn on top anyway, this keeps hit-testing simple
  gui.dropdown("lstPreset", "Preset", lib.presetNames(), 10, 10, 185, 20);
  gui.dropdown("lstPalette", "Palette", lib.paletteNames(), 205, 10, 185, 20);
  gui.dropdown("lstMapping", "Colour by", Arrays.asList(MAPPING_LABELS), 10, 36, 185, 10);
  gui.dropdown("lstBlend", "Blend", Arrays.asList(BLEND_LABELS), 205, 36, 185, 10);
  gui.dropdown("lstFavorite", "Favourites (" + favs.files().size() + ")", favoriteLabels(), 10, 62, 185, 20);
  gui.dropdown("lstMode", "Mode", Arrays.asList(MODE_LABELS), x, modeY, w, 10);
  gui.dropdown("lstVariant", "Colour variant", Arrays.asList(VARIANT_LABELS), x, variantY, w, 10);

  updatingUI = false;
}

int section(String title, int x, int y) {
  gui.label("sec_" + title, title.toUpperCase(), x - 4, y, color(150, 190, 255));
  return y + 16;
}

/** Grey info line that belongs to one mode. */
void infoLabel(String name, String mode, int x, int y) {
  gui.label(name, "", x - 4, y, color(170));
  controlMode.put(name, mode);
}

String nameOf(String path) {
  return "s_" + path.replace('.', '_');
}

Gui.Slider slider(String name) { return (Gui.Slider) gui.get(name); }
Gui.Toggle toggle(String name) { return (Gui.Toggle) gui.get(name); }
Gui.Dropdown dropdown(String name) { return (Gui.Dropdown) gui.get(name); }
Gui.Label label(String name) { return (Gui.Label) gui.get(name); }

int slider(String path, String label, float min, float max, int x, int y, int w, int h) {
  String name = nameOf(path);
  sliderDefs.put(name, new String[] { path, label, str(min), str(max), "1", "" });
  if (buildMode != null) controlMode.put(name, buildMode);
  gui.slider(name, label, x, y, w, h, min, max);
  return y;
}

/** Slider for whole numbers (teeth, counts): the value is rounded. */
int intSlider(String path, String label, float min, float max, int x, int y, int w, int h) {
  slider(path, label, min, max, x, y, w, h);
  sliderDefs.get(nameOf(path))[5] = "int";
  slider(nameOf(path)).setInteger(true);
  return y;
}

/** Index of the colour variant in pen.palette.variant (0 = original). */
int variantIndex() {
  String v = params.pen().getJSONObject("palette").getString("variant", "original");
  int i = Arrays.asList(Palette.VARIANTS).indexOf(v);
  return max(0, i);
}

/** Short number without trailing zeros, e.g. 6, -4, 1.5. */
String fmt(double v) {
  String t = String.format(Locale.ROOT, "%.3f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
  return t.equals("-0") ? "0" : t;
}

String modeLabel(String mode) {
  for (int i = 0; i < Generator.MODES.length; i++) if (Generator.MODES[i].equals(mode)) return MODE_LABELS[i];
  return mode;
}

String mappingLabel(String mapping) {
  int i = Arrays.asList(Palette.MAPPINGS).indexOf(mapping);
  return i >= 0 ? MAPPING_LABELS[i] : mapping;
}

String blendLabel(String blend) {
  int i = Arrays.asList(Params.BLEND_MODES).indexOf(blend);
  return i >= 0 ? BLEND_LABELS[i] : blend;
}

/** Does the control belong to the mode? Controls without an entry apply everywhere. */
boolean inMode(String name, String mode) {
  String m = controlMode.get(name);
  return m == null || Arrays.asList(m.split(",")).contains(mode);
}

/** Show only the controls of the active mode. */
void updateModeVisibility() {
  String mode = params.mode();
  for (String name : controlMode.keySet()) {
    Gui.Widget c = gui.get(name);
    if (c != null) c.visible = inMode(name, mode);
  }
}

/** JSON path behind a control; the epicycle and wheel controls point at the selected circle or wheel. */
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

/** Change the number of wheels; a new wheel rolls inside the last one and has about half as many teeth. */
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

/** Change the number of epicycle circles; new circles are smaller and faster than the last one. */
void setEpiCount(int n) {
  JSONArray c = epiCircles();
  n = constrain(n, 1, Modes.EPI_MAX_CIRCLES);  // safety limit 256, practically unlimited
  while (c.size() > n) c.remove(c.size() - 1);
  while (c.size() < n) {
    JSONObject last = c.getJSONObject(c.size() - 1);
    double r = Math.max(1, Math.round(last.getDouble("radius", 100) * 0.5));
    double f = last.getDouble("rpm", 1);
    c.append(Params.circle(r, f >= 0 ? -(Math.abs(f) + 3) : Math.abs(f) + 3, 0));
  }
  epiSel = min(epiSel, n - 1);
}

/** Switch mode: remember the current machine (with name and source), load the remembered or default values of the new mode. */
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
    old = JSONObject.parse(old.toString()); // copy: the stash stays unchanged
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
  showStatus("Mode: " + modeLabel(mode));
}

int toggleRow(String[] paths, String[] labels, int x, int y) {
  for (int i = 0; i < paths.length; i++) {
    String name = "t_" + paths[i].replace('.', '_');
    toggleDefs.put(name, paths[i]);
    gui.toggle(name, labels[i], x + i * 133, y);
    if (buildMode != null) controlMode.put(name, buildMode);
  }
  return y + 18;
}

/** Set sliders, toggles and lists to the current parameters without firing events. */
void syncUI() {
  if (gui == null) return;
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
    float lo = parseFloat(e.getValue()[2]), hi = parseFloat(e.getValue()[3]);
    // do not clip values outside the range: widen the range instead
    slider(e.getKey()).setRange(min(lo, (float) v), max(hi, (float) v)).setValue((float) v);
  }
  for (Map.Entry<String, String> e : toggleDefs.entrySet()) {
    if (!inMode(e.getKey(), mode)) continue;
    toggle(e.getKey()).setOn(toggleState(e.getValue(), pal));
  }
  dropdown("lstPalette").setCaption("Palette: " + pal.name).select(lib.paletteNames().indexOf(pal.name));
  dropdown("lstMapping").setCaption("Colour by: " + mappingLabel(pal.mapping))
    .select(Arrays.asList(Palette.MAPPINGS).indexOf(pal.mapping));
  dropdown("lstBlend").setCaption("Blend: " + blendLabel(params.blendMode()))
    .select(Arrays.asList(Params.BLEND_MODES).indexOf(params.blendMode()));
  dropdown("lstPreset").setCaption("Preset: " + params.name()).select(lib.presetNames().indexOf(params.name()));
  dropdown("lstMode").setCaption("Mode: " + modeLabel(mode)).select(Arrays.asList(Generator.MODES).indexOf(mode));
  dropdown("lstVariant").setCaption("Colour variant: " + VARIANT_LABELS[variantIndex()]).select(variantIndex());
  if (mode.equals(Generator.SPIROGRAPH)) {
    JSONArray wl = spiroWheels();
    int n = wl.size();
    slider(nameOf("ui.spiro.count")).setRange(1, max(4, n + 2)).setValue(n);
    slider(nameOf("ui.spiro.index")).setRange(1, max(2, n)).setValue(spiroSel + 1);
    StringBuilder sb = new StringBuilder("Ring " + fmt(params.get("machine.spirograph.ringTeeth")));
    for (int i = 0; i < n; i++) {
      JSONObject k = wl.getJSONObject(i);
      String t = ("epi".equals(k.getString("type", "hypo")) ? " outside " : " inside ") + fmt(k.getDouble("teeth", 0));
      sb.append(i == spiroSel ? " [" + t.trim() + "]" : t);
    }
    label("spiroList").setText(sb.toString());
  }
  if (mode.equals(Generator.EPICYCLES)) {
    int n = epiCircles().size();
    slider(nameOf("ui.epi.count")).setRange(1, max(8, n + 4)).setValue(n);
    slider(nameOf("ui.epi.index")).setRange(1, max(2, n)).setValue(epiSel + 1);
    StringBuilder sb = new StringBuilder();
    JSONArray c = epiCircles();
    // with many circles show only a window around the selected one
    int from = max(0, min(epiSel - 5, c.size() - 12)), to = min(c.size(), from + 12);
    if (from > 0) sb.append("…  ");
    for (int i = from; i < to; i++) {
      JSONObject k = c.getJSONObject(i);
      sb.append(i == epiSel ? "[" : "").append(fmt(k.getDouble("rpm", 0)))
        .append(i == epiSel ? "]" : "").append(i < to - 1 ? "  " : "");
    }
    if (to < c.size()) sb.append("  …");
    label("epiList").setText("Frequencies: " + sb);
  }
  if (mode.equals(Generator.MAURER)) {
    Generator gm = CoreJson.generator(params.machine());
    if (gm instanceof Maurer) label("maurerInfo").setText(((Maurer) gm).steps + " lines until the figure closes");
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

/** A control was changed by the user. */
void controlEvent(String name, float v) {
  if (updatingUI || params == null) return;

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
    if (path.startsWith("machine.maurer.")) syncUI(); // show the line count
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
  int i = (int) v;
  if (name.equals("lstMode")) {
    setMode(Generator.MODES[i]);
  } else if (name.equals("lstPreset")) {
    loadPreset(lib.presetNames().get(i));
  } else if (name.equals("lstFavorite")) {
    List<File> fav = favs.files();
    if (i < fav.size()) fileSelected(fav.get(i));
  } else if (name.equals("lstPalette")) {
    JSONObject pal = new JSONObject();
    pal.setString("ref", lib.paletteNames().get(i));
    // the chosen colour variant is kept when the palette changes
    String variant = params.pen().getJSONObject("palette").getString("variant", null);
    if (variant != null) pal.setString("variant", variant);
    params.pen().setJSONObject("palette", pal);
    syncUI();
    markDirty();
  } else if (name.equals("lstVariant")) {
    JSONObject pal = params.pen().getJSONObject("palette");
    if (i == 0) pal.remove("variant"); else pal.setString("variant", Palette.VARIANTS[i]);
    syncUI();
    markDirty();
  } else if (name.equals("lstMapping")) {
    params.pen().getJSONObject("palette").setString("mapping", Palette.MAPPINGS[i]);
    syncUI();
    markDirty();
  } else if (name.equals("lstBlend")) {
    params.pen().setString("blendMode", Params.BLEND_MODES[i]);
    syncUI();
    markDirty();
  } else if (name.equals("btnRedraw")) {
    lib.reload();
    markDirty();
  } else if (name.equals("btnLoad")) {
    selectInput("Load image or parameters (PNG, SVG, JSON)", "fileSelected");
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
  if (gui.isTyping() || gui.isListOpen()) return;  // keys belong to the control being edited
  switch (Character.toLowerCase(key)) {
    case 's': startExport(); break;
    case 'v': startVideo(); break;
    case 'r': markDirty(); break;
    case 'l': selectInput("Load image or parameters (PNG, SVG, JSON)", "fileSelected"); break;
    case 'u': importFromClipboard(); break;
    case 'm': showMachine = !showMachine; syncUI(); break;
    case 'o': showGallery = !showGallery; loadGallery(); syncUI(); break;
    case 'z': randomize(); break;
    case 'f': setFavorite(!favs.contains(params, lib.resolvePalette(params))); syncFavorite(); break;
  }
}

// ------------------------------------------------------------------ favourites

List<String> favoriteLabels() {
  List<String> r = new ArrayList<String>();
  for (File f : favs.files()) r.add(Favorites.label(f));
  return r;
}

/** Save or remove the current state as a favourite (toggle, key F). */
void setFavorite(boolean on) {
  try {
    Palette pal = lib.resolvePalette(params);
    if (on) showStatus("Favourite saved: " + favs.add(params, pal).getName());
    else if (favs.remove(params, pal) > 0) showStatus("Favourite removed");
  } catch (Exception e) {
    showStatus("Favourite not saved: " + e.getMessage());
  }
  dropdown("lstFavorite").setItems(favoriteLabels()).setCaption("Favourites (" + favs.files().size() + ")");
}

/** Set the favourite toggle to the current state without firing an event. */
void syncFavorite() {
  if (gui == null || params == null) return;
  toggle("t_ui_favorite").setOn(favs.contains(params, lib.resolvePalette(params)));
}

/** New random machine in the active mode (harmonograph: Randomizer D of the original); pen and export stay. */
void randomize() {
  String mode = params.mode();
  setParams(Randomizer.random(params, new java.util.Random()));
  showStatus(mode.equals(Generator.HARMONOGRAPH) ? "Random machine (Randomizer D)" : "Random: " + modeLabel(mode));
}
