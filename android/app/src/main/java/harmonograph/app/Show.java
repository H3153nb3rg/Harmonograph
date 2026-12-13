package harmonograph.app;

import android.content.SharedPreferences;
import harmonograph.core.Palette;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;

/**
 * Ablauf der Darstellung (Konzept 3, 5 und 6): Szenen mit langsamem Entstehen,
 * Kamerafahrt, Farbfluss und Übergang; Gesten legen sich darüber und werden
 * nach einer Pause weich vom Autopiloten übernommen.
 *
 * Alle Methoden laufen auf dem GL-Thread, nur die Kurvenberechnung im Hintergrund.
 */
final class Show {
  enum Mode { AUTOPILOT, BROWSE }

  /** Rückmeldungen an die Oberfläche (Hinweise wie „Favorit gespeichert“). */
  interface Listener {
    void onMessage(String text);
  }

  private static final float FADE_SEC = 2.5f;
  private static final float QUICK_FADE_SEC = 0.35f;
  private static final float BROWSE_DRAW_SEC = 6f;

  private final Library lib;
  private final SharedPreferences prefs;
  private final Listener listener;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final AtomicInteger generation = new AtomicInteger();
  private final AtomicReference<Curve> ready = new AtomicReference<>();
  private final Random rnd = new Random();

  Mode mode;
  private List<Library.Entry> playlist = new ArrayList<>();
  private int index;

  private Curve curve;              // wird gezeigt
  private JSONObject currentParams; // inkl. per Tippen gewählter Palette
  private Palette palette;
  private boolean paletteDirty;

  // Zeitachse der aktuellen Szene (Sekunden)
  private float sceneTime;
  private float fadeOut = -1;       // >= 0: Szene blendet aus, Wert = verstrichene Zeit
  private float fadeOutLen = FADE_SEC;
  private int pendingStep;          // Richtung des nächsten Modells nach dem Ausblenden
  private float phaseShift;
  private float autoRot;
  private boolean waitingForNext = true; // nach dem Ausblenden schwarz bis die nächste Kurve da ist

  // Kamerafahrt: Ziel im Detail
  private float tourX, tourY, tourZoom;
  private float rotSpeed;

  // Gesten: Abweichung vom Autopiloten
  private float userZoom = 1, userRot, userPanX, userPanY;
  private float idle = 1e9f;

  final CurveRenderer.View view = new CurveRenderer.View();

  Show(Library lib, SharedPreferences prefs, Mode mode, Listener listener) {
    this.lib = lib;
    this.prefs = prefs;
    this.mode = mode;
    this.listener = listener;
    rebuildPlaylist();
    if (!playlist.isEmpty()) index = rnd.nextInt(playlist.size());
    startLoading();
  }

  float drawSeconds() {
    return mode == Mode.BROWSE ? BROWSE_DRAW_SEC : Prefs.drawSeconds(prefs);
  }

  void rebuildPlaylist() {
    List<Library.Entry> list = new ArrayList<>();
    if (Prefs.onlyFavorites(prefs) && !lib.favorites.isEmpty()) list.addAll(lib.favorites);
    else {
      list.addAll(lib.favorites);
      list.addAll(lib.presets);
    }
    if (Prefs.shuffle(prefs)) Collections.shuffle(list, rnd);
    playlist = list;
    index = Math.min(index, Math.max(0, list.size() - 1));
  }

  // ------------------------------------------------------------------ Laden

  private void startLoading() {
    if (playlist.isEmpty()) return;
    Library.Entry e = playlist.get(index);
    load(e.name, e.params);
  }

  private void load(String name, JSONObject params) {
    final int gen = generation.incrementAndGet();
    final Palette pal = lib.displayPalette(params, Prefs.brightenDark(prefs));
    final float maxZoom = Prefs.maxZoom(prefs);
    worker.execute(() -> {
      Curve c = Curve.build(name, params, pal, maxZoom, () -> generation.get() != gen);
      if (c != null && generation.get() == gen) ready.set(c);
    });
  }

  // ------------------------------------------------------------------ Zeit

  /** Einen Schritt weiterrechnen; dt in Sekunden. */
  void update(float dt) {
    Curve c = ready.getAndSet(null);
    if (c != null) {
      curve = c;
      currentParams = c.params;
      palette = c.palette;
      paletteDirty = true;
      if (waitingForNext) {
        waitingForNext = false;
        beginScene();
      }
    }
    if (curve == null || waitingForNext) {
      view.fade = 0;
      return;
    }

    sceneTime += dt;
    idle += dt;
    float draw = drawSeconds();
    float tour = mode == Mode.BROWSE ? Float.MAX_VALUE : Prefs.tourSeconds(prefs);

    // Entstehen
    view.drawn = sceneTime >= draw ? 1 : ease(sceneTime / draw);

    // Kamera des Autopiloten
    float autoZoom = 1, autoX = 0, autoY = 0;
    if (mode == Mode.AUTOPILOT) {
      float strength = Prefs.motion(prefs);
      autoZoom = 1 + 0.12f * strength * view.drawn;
      if (sceneTime > draw) {
        float k = Math.min(1, (sceneTime - draw) / tour);
        float bell = (float) Math.sin(Math.PI * k);           // 0 → 1 → 0
        bell = bell * bell * (3 - 2 * bell);
        autoZoom = 1 + 0.12f * strength + (tourZoom - 1) * bell;
        autoX = tourX * bell;
        autoY = tourY * bell;
        phaseShift += dt / 90f * strength;                     // Farbfluss
      }
      if (sceneTime > draw + tour && fadeOut < 0) next(1, FADE_SEC);
    }
    autoRot += rotSpeed * dt * (mode == Mode.AUTOPILOT ? 1 : 0.25f);

    // Gesten weich zurückführen, wenn eine Weile nichts kam
    float pause = Prefs.gesturePause(prefs);
    if (idle > pause && mode == Mode.AUTOPILOT) {
      float k = 1 - (float) Math.exp(-dt / 2.5f);
      userZoom += (1 - userZoom) * k;
      userPanX -= userPanX * k;
      userPanY -= userPanY * k;
      userRot -= userRot * k;
    }

    view.rotation = autoRot + userRot;
    view.zoom = autoZoom * userZoom;
    view.focusX = autoX + userPanX;
    view.focusY = autoY + userPanY;
    view.phaseShift = phaseShift;

    // Einblenden zu Beginn, Ausblenden am Ende
    float in = Math.min(1, sceneTime / FADE_SEC);
    float out = 1;
    if (fadeOut >= 0) {
      fadeOut += dt;
      out = Math.max(0, 1 - fadeOut / fadeOutLen);
      if (out <= 0) {
        fadeOut = -1;
        step(pendingStep);
      }
    }
    view.fade = Math.min(in, out);
  }

  private void beginScene() {
    sceneTime = 0;
    phaseShift = 0;
    autoRot = rnd.nextFloat() * 6.2832f;
    float strength = Prefs.motion(prefs);
    rotSpeed = (rnd.nextBoolean() ? 1 : -1) * (float) (2 * Math.PI / 600) * strength;
    tourZoom = 1.6f + (Prefs.maxZoom(prefs) - 1.6f) * rnd.nextFloat();
    float[] f = curve.focusPoints;
    if (f.length >= 2) {
      int i = rnd.nextInt(f.length / 2);
      tourX = f[i * 2];
      tourY = f[i * 2 + 1];
    } else {
      tourX = tourY = 0;
    }
    if (mode == Mode.BROWSE || idle > Prefs.gesturePause(prefs)) {
      userZoom = 1;
      userRot = userPanX = userPanY = 0;
    }
  }

  private static float ease(float x) {
    return (float) (0.5 - 0.5 * Math.cos(Math.PI * Math.max(0, Math.min(1, x))));
  }

  // ------------------------------------------------------------------ Gesten

  /** Wischen links/rechts: anderes Modell. */
  void next(int dir, float fadeSec) {
    if (playlist.isEmpty()) return;
    if (curve == null || waitingForNext) {
      step(dir);
      return;
    }
    pendingStep = dir;
    fadeOutLen = fadeSec;
    fadeOut = 0;
  }

  void swipe(int dir) {
    touch();
    next(dir, QUICK_FADE_SEC);
  }

  private void step(int dir) {
    if (playlist.isEmpty()) return;
    index = ((index + dir) % playlist.size() + playlist.size()) % playlist.size();
    waitingForNext = true;
    startLoading();
  }

  /** Tippen: nächste Palette; bei anderem Farb-Mapping wird die Kurve neu berechnet. */
  void nextPalette() {
    touch();
    if (curve == null) return;
    List<String> names = lib.paletteNames();
    if (names.isEmpty()) return;
    int i = names.indexOf(palette.name);
    String name = names.get((i + 1) % names.size());
    JSONObject p = lib.withPalette(currentParams, name);
    Palette pal = lib.displayPalette(p, Prefs.brightenDark(prefs));
    currentParams = p;
    if (pal.mapping.equals(curve.palette.mapping)) {
      palette = pal;
      paletteDirty = true;
    } else {
      load(curve.name, p);   // gleiche Kurve, andere Farbsteuerung: ohne neue Szene tauschen
    }
    listener.onMessage("Palette: " + name);
  }

  /** Wischen nach unten: nächste harmonische Farbvariante derselben Palette (nur Textur-Tausch). */
  void nextVariant() {
    touch();
    if (curve == null || currentParams == null) return;
    List<String> v = java.util.Arrays.asList(Palette.VARIANTS);
    String next = v.get((v.indexOf(Library.variant(currentParams)) + 1) % v.size());
    JSONObject p = lib.withVariant(currentParams, next);
    currentParams = p;
    palette = lib.displayPalette(p, Prefs.brightenDark(prefs));
    paletteDirty = true;
    listener.onMessage("Farbvariante: " + VARIANT_LABELS[v.indexOf(next)]);
  }

  /** Anzeige zu Palette.VARIANTS. */
  static final String[] VARIANT_LABELS = { "Original", "heller", "dunkler", "Pastell", "analog (+30°)", "komplementär", "triadisch (+120°)" };

  /** Wischen nach oben: Favorit setzen oder aufheben. */
  void toggleFavorite() {
    touch();
    if (currentParams == null) return;
    try {
      boolean on = lib.toggleFavorite(currentParams);
      listener.onMessage(on ? "♥ Favorit gespeichert" : "Favorit entfernt");
    } catch (Exception e) {
      listener.onMessage("Favorit nicht gespeichert: " + e.getMessage());
    }
  }

  void gesture(float zoomFactor, float rotDelta, float panDxPx, float panDyPx, int viewW, int viewH) {
    touch();
    userZoom = Math.max(0.3f, Math.min(20f, userZoom * zoomFactor));
    userRot += rotDelta;
    if (curve != null) {
      // Verschieben in Bildschirmpixeln in Weltkoordinaten umrechnen (Drehung beachten)
      float minDim = Math.min(viewW, viewH);
      float scale = (float) (0.45 * minDim / curve.maxRadius * view.zoom);
      double a = -view.rotation;
      float wx = (float) (panDxPx * Math.cos(a) - panDyPx * Math.sin(a)) / scale;
      float wy = (float) (panDxPx * Math.sin(a) + panDyPx * Math.cos(a)) / scale;
      userPanX -= wx;
      userPanY -= wy;
    }
  }

  private void touch() {
    idle = 0;
  }

  // ------------------------------------------------------------------ Darstellung

  /** Palette, die gerade gilt; liefert true, wenn sie neu an den Renderer muss. */
  boolean takePaletteChange() {
    boolean d = paletteDirty;
    paletteDirty = false;
    return d;
  }

  Palette palette() {
    return palette;
  }

  Curve curve() {
    return curve;
  }

  void setMode(Mode m) {
    mode = m;
    touch();
  }

  void shutdown() {
    generation.incrementAndGet();
    worker.shutdownNow();
  }
}
