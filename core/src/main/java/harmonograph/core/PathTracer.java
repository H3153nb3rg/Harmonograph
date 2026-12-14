package harmonograph.core;
/**
 * Läuft die Kurve mit adaptiver Schrittweite ab (Konzept Abschnitt 3, Punkt 6 und 7).
 *
 * Jeder Aufruf von next() liefert den nächsten Punkt in Weltkoordinaten samt
 * Attributen. Ein Segment ist höchstens maxSeg lang (Weltkoordinaten), sodass
 * die Kurve im Zielraster glatt bleibt.
 */
public class PathTracer {
  final Generator m;
  public final double T;
  final double maxSeg, dtMax, dtMin;
  double dt;
  boolean started, done;

  // Ausgabe des letzten next()
  public double x, y, t, len, speed, curvature;
  /** true: Punkt ist mit dem vorigen verbunden (Segment zeichnen). */
  public boolean connected;
  public long points, gaps;

  private boolean hasPrev;
  private double dirX, dirY;
  private boolean hasDir;
  private final double[] q = new double[2];

  public PathTracer(Generator m, double period, double maxSeg) {
    this.m = m;
    this.T = period;
    this.maxSeg = maxSeg;
    // höchstens 1/256 Umdrehung der schnellsten Achse pro Schritt
    this.dtMax = 1.0 / (m.maxAbsRpm() * 256.0);
    this.dtMin = dtMax * 1e-7;
    this.dt = dtMax / 16;
  }

  public boolean isDone() { return done; }
  public double progress() { return T <= 0 ? 1 : Math.min(1, t / T); }

  public boolean next() {
    if (done) return false;
    if (!started) {
      started = true;
      t = 0;
      if (m.penOnCanvas(0, q)) {
        x = q[0]; y = q[1];
        hasPrev = true; connected = false; points++;
        return true;
      }
      hasPrev = false;
    }
    double step = dt;
    while (true) {
      if (t >= T) { done = true; return false; }
      double tn = Math.min(t + step, T);
      double nb = m.nextBreak(t); // Ecke (Maurer-Rose) genau treffen
      if (nb > t && nb < tn) tn = nb;
      boolean valid = m.penOnCanvas(tn, q);
      if (!valid) {
        // mechanisch unmögliche Stellung: Stift abheben, weiterlaufen
        if (hasPrev) gaps++;
        hasPrev = false; hasDir = false;
        t = tn;
        step = dtMax;
        continue;
      }
      if (!hasPrev) {
        t = tn; x = q[0]; y = q[1];
        hasPrev = true; connected = false; points++;
        dt = dtMax / 16;
        return true;
      }
      double dx = q[0] - x, dy = q[1] - y;
      double dist = Math.sqrt(dx * dx + dy * dy);
      if (dist > maxSeg && step > dtMin) { step *= 0.5; continue; }

      // Punkt annehmen
      double ux = 0, uy = 0;
      if (dist > 0) { ux = dx / dist; uy = dy / dist; }
      if (hasDir && dist > 0) {
        double cross = dirX * uy - dirY * ux, dot = dirX * ux + dirY * uy;
        curvature = Math.abs(Math.atan2(cross, dot)) / dist;
      } else curvature = 0;
      if (dist > 0) { dirX = ux; dirY = uy; hasDir = true; }
      speed = dist / (tn - t);
      len += dist;
      t = tn; x = q[0]; y = q[1];
      connected = true;
      points++;
      dt = dist < maxSeg * 0.35 ? Math.min(step * 1.6, dtMax) : step;
      return true;
    }
  }
}
