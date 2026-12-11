import harmonograph.core.*;
/**
 * Eine Zeichnung in einer bestimmten Pixelgröße: verbindet Mechanik,
 * Pfad, Palette und Rasterizer. Kann schrittweise (Vorschau, Video) oder in
 * einem Zug (Export) gezeichnet werden.
 */
public class Drawing {
  public final Params params;
  public final Machine machine;
  public final Analysis analysis;
  public final Palette palette;
  public final Raster16 raster;
  public final int size;
  public final double scale;
  final PathTracer tracer;
  final double hw;
  final float alphaFactor;
  int currentIndex = -1;
  double lastPx, lastPy;
  public long segments;

  public Drawing(Params params, Machine machine, Analysis analysis, Palette palette, int size) {
    this.params = params;
    this.machine = machine;
    this.analysis = analysis;
    this.palette = palette;
    this.size = size;
    this.raster = new Raster16(size, size);
    this.scale = analysis.scale(size, params.marginRel(), params.zoom());
    double maxSegPx = params.render().getDouble("maxSegmentPx", 0.5);
    this.tracer = new PathTracer(machine, analysis.period, maxSegPx / scale);
    this.hw = params.strokeWidthRel() * size / 2.0;
    this.alphaFactor = params.alphaFactor();
    if (params.blackBackground()) raster.clear(0, 0, 0); else raster.clear(1, 1, 1);
    raster.setBlend(params.blendMode());
    raster.setClipCircle(params.cut(), size / 2f, size / 2f, size / 2f);
  }

  public double px(double x) { return size / 2.0 + x * scale; }
  public double py(double y) { return size / 2.0 + y * scale; } // y nach unten wie im Original

  public boolean isDone() { return tracer.isDone(); }
  public double progress() { return tracer.progress(); }
  public double currentT() { return tracer.t; }

  /** Zeichnet bis zu maxPoints weitere Punkte. Liefert false, wenn fertig. */
  public boolean step(long maxPoints) {
    for (long n = 0; n < maxPoints; n++) {
      if (!advance()) { raster.flush(); return false; }
    }
    raster.flush();
    return true;
  }

  /** Zeichnet, bis die Maschinenzeit t erreicht ist. */
  public boolean stepUntil(double tTarget) {
    while (tracer.t < tTarget) {
      if (!advance()) { raster.flush(); return false; }
    }
    raster.flush();
    return !tracer.isDone();
  }

  /** Bis zum Ende zeichnen; listener (optional) erhält den Fortschritt 0..1. */
  public void drawAll(java.util.function.DoubleConsumer listener) {
    long n = 0;
    while (advance()) {
      if (listener != null && (++n & 0xffff) == 0) listener.accept(tracer.progress());
    }
    raster.flush();
    if (listener != null) listener.accept(1);
  }

  private boolean advance() {
    if (!tracer.next()) return false;
    double x = px(tracer.x), y = py(tracer.y);
    if (tracer.connected) {
      int idx = palette.index(mappingValue(palette.mapping, tracer, analysis));
      if (idx != currentIndex) {
        currentIndex = idx;
        float[] l = palette.lut;
        int k = idx * 4;
        raster.setColor(l[k], l[k + 1], l[k + 2], Math.min(1f, l[k + 3] * alphaFactor));
      }
      raster.segment(lastPx, lastPy, x, y, hw);
      segments++;
    }
    lastPx = x; lastPy = y;
    return true;
  }

  /** Steuergröße der Farbe, normiert auf 0..1 (Konzept Abschnitt 4). */
  public static double mappingValue(String mapping, PathTracer p, Analysis a) {
    switch (mapping) {
      case "time": return a.period > 0 ? p.t / a.period : 0;
      case "angle": return (Math.atan2(p.y, p.x) + Math.PI) / (2 * Math.PI);
      case "radius": return Math.min(1, Math.sqrt(p.x * p.x + p.y * p.y) / a.maxRadius);
      case "speed": return a.maxSpeed > 0 ? Math.min(1, p.speed / a.maxSpeed) : 0;
      case "curvature": return Math.atan(p.curvature * a.maxRadius * 0.05) / (Math.PI / 2);
      default: return Math.min(1, p.len / a.totalLength);
    }
  }
}
