package harmonograph.app;

import harmonograph.core.Analysis;
import harmonograph.core.ColorMapping;
import harmonograph.core.Generator;
import harmonograph.core.Palette;
import harmonograph.core.PathTracer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Random;
import org.json.JSONObject;

/**
 * Die Kurve eines Modells als Punktliste für die Grafikkarte, einmal im
 * Hintergrund berechnet (Konzept 8.3). Je Punkt vier floats:
 * x, y (Weltkoordinaten, y nach unten), u (Farbsteuergröße 0..1, vor Zyklen
 * und Phase), c (1 = mit dem vorigen Punkt verbunden, 0 = Stift abgehoben).
 */
final class Curve {
  static final int FLOATS_PER_POINT = 4;
  /** Obergrenze, damit auch große Kurven flüssig bleiben. */
  static final int MAX_POINTS = 450_000;

  final String name;
  final JSONObject params;
  final Palette palette;
  final FloatBuffer points;
  final int count;
  final double maxRadius;
  /** Strichbreite in Weltkoordinaten (relativ zur Bildkante wie am Desktop). */
  final float strokeWorld;
  final float alphaFactor;
  final boolean whiteBackground;
  final String blendMode;
  /** Stellen hoher Liniendichte als Ziele der Kamerafahrt (x, y abwechselnd). */
  final float[] focusPoints;

  private Curve(String name, JSONObject params, Palette palette, FloatBuffer points, int count, double maxRadius,
      float strokeWorld, float alphaFactor, boolean white, String blend, float[] focus) {
    this.name = name;
    this.params = params;
    this.palette = palette;
    this.points = points;
    this.count = count;
    this.maxRadius = maxRadius;
    this.strokeWorld = strokeWorld;
    this.alphaFactor = alphaFactor;
    this.whiteBackground = white;
    this.blendMode = blend;
    this.focusPoints = focus;
  }

  /** Abbruch, wenn eine neuere Berechnung angefordert wurde. */
  interface Cancel {
    boolean cancelled();
  }

  static Curve build(String name, JSONObject params, Palette pal, double maxZoom, Cancel cancel) {
    Generator m = AppJson.generator(params.optJSONObject("machine"));
    double maxMinutes = AppJson.obj(params, "render").optDouble("maxMinutes", 5000);
    Analysis a = Analysis.of(m, maxMinutes);
    if (cancel.cancelled()) return null;

    double margin = AppJson.obj(params, "export").optDouble("marginRel", 0.05);
    JSONObject pen = AppJson.obj(params, "pen");
    // Welt-Einheiten je Bildkante: Bild hat die Kante 1, Radius maxRadius füllt (0.5 - margin)
    double worldPerEdge = a.maxRadius / (0.5 - margin);
    float stroke = (float) (pen.optDouble("strokeWidthRel", 0.0008) * worldPerEdge);
    float alpha = (float) Math.max(0, Math.min(1, pen.optDouble("alpha", 0.5)));

    // Segmentlänge: rund 1 px bei einer 2000-px-Darstellung im größten Zoom,
    // aber nie mehr Punkte als MAX_POINTS
    double maxSeg = Math.max(worldPerEdge / (2000 * maxZoom), a.totalLength / (MAX_POINTS * 0.9));
    PathTracer pt = new PathTracer(m, a.period, maxSeg);
    FloatBuffer buf = ByteBuffer.allocateDirect(MAX_POINTS * FLOATS_PER_POINT * 4)
      .order(ByteOrder.nativeOrder()).asFloatBuffer();
    int n = 0;
    while (n < MAX_POINTS && pt.next()) {
      if ((n & 0x3fff) == 0 && cancel.cancelled()) return null;
      buf.put((float) pt.x).put((float) pt.y)
        .put((float) ColorMapping.value(pal.mapping, pt, a))
        .put(pt.connected ? 1f : 0f);
      n++;
    }
    buf.flip();

    String bg = AppJson.obj(params, "export").optString("background", "black");
    return new Curve(params.optString("name", name), params, pal, buf, n, a.maxRadius, stroke, alpha,
      "white".equals(bg), pen.optString("blendMode", "normal"), focusPoints(buf, n, a.maxRadius));
  }

  /** Einige Punkte in dichten Bereichen, gefunden über ein grobes Dichteraster. */
  private static float[] focusPoints(FloatBuffer buf, int n, double maxR) {
    final int G = 24;
    int[] grid = new int[G * G];
    for (int i = 0; i < n; i++) {
      float x = buf.get(i * FLOATS_PER_POINT), y = buf.get(i * FLOATS_PER_POINT + 1);
      int gx = (int) ((x / maxR * 0.5 + 0.5) * (G - 1)), gy = (int) ((y / maxR * 0.5 + 0.5) * (G - 1));
      if (gx >= 0 && gy >= 0 && gx < G && gy < G) grid[gy * G + gx]++;
    }
    int[] order = new int[G * G];
    for (int i = 0; i < order.length; i++) order[i] = i;
    // die 12 dichtesten Zellen (einfaches Teilsortieren)
    int k = Math.min(12, order.length);
    for (int i = 0; i < k; i++) {
      int best = i;
      for (int j = i + 1; j < order.length; j++) if (grid[order[j]] > grid[order[best]]) best = j;
      int t = order[i]; order[i] = order[best]; order[best] = t;
    }
    float[] r = new float[k * 2];
    for (int i = 0; i < k; i++) {
      int c = order[i];
      r[i * 2] = (float) (((c % G) + 0.5) / (G - 1) * 2 - 1) * (float) maxR * 0.95f;
      r[i * 2 + 1] = (float) (((c / G) + 0.5) / (G - 1) * 2 - 1) * (float) maxR * 0.95f;
    }
    // in zufälliger Reihenfolge, damit die Fahrten abwechseln
    Random rnd = new Random();
    for (int i = k - 1; i > 0; i--) {
      int j = rnd.nextInt(i + 1);
      float tx = r[i * 2], ty = r[i * 2 + 1];
      r[i * 2] = r[j * 2]; r[i * 2 + 1] = r[j * 2 + 1];
      r[j * 2] = tx; r[j * 2 + 1] = ty;
    }
    return r;
  }
}
