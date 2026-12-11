package harmonograph.core;
/**
 * Auflösungsunabhängige Voranalyse der Kurve: Periode, maximaler Radius,
 * Gesamtlänge, Höchstgeschwindigkeit. Vorschau, PNG, SVG und Video benutzen
 * dieselben Werte, daher stimmen Maßstab und Farbverlauf überall überein.
 */
public class Analysis {
  public double period, maxRadius, totalLength, maxSpeed;
  public long points, gaps;
  public boolean truncated;

  public static final long MAX_POINTS = 6_000_000L;

  public static Analysis of(Machine m, double maxMinutes) {
    Analysis a = new Analysis();
    a.period = m.period(maxMinutes);
    double reach = Math.abs(m.offsetX) + Math.abs(m.offsetY) + m.handDistance
      + m.rightArm1 + m.rightArm2 + Math.abs(m.rightExt);
    PathTracer pt = new PathTracer(m, a.period, Math.max(reach, 1) / 2000.0);
    double r2max = 0;
    while (pt.next()) {
      double r2 = pt.x * pt.x + pt.y * pt.y;
      if (r2 > r2max) r2max = r2;
      if (pt.connected && pt.speed > a.maxSpeed) a.maxSpeed = pt.speed;
      if (pt.points > MAX_POINTS) { a.truncated = true; break; }
    }
    a.maxRadius = Math.sqrt(r2max);
    if (a.maxRadius < 1e-9) a.maxRadius = 1;
    a.totalLength = Math.max(pt.len, 1e-9);
    a.points = pt.points;
    a.gaps = pt.gaps;
    if (a.truncated) a.period = pt.t; // gekürzt zeichnen, damit alle Pfade gleich enden
    return a;
  }

  /** Maßstab Welt -> Pixel für ein quadratisches Bild der Kantenlänge sizePx. */
  public double scale(double sizePx, double marginRel, double zoom) {
    return (0.5 - marginRel) * sizePx / maxRadius * zoom;
  }
}
