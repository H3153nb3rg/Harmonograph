package harmonograph.core;

/** Steuergröße der Farbe, normiert auf 0..1 (Konzept Abschnitt 4). */
public final class ColorMapping {
  private ColorMapping() {}

  public static double value(String mapping, PathTracer p, Analysis a) {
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
