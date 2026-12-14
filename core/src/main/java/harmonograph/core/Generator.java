package harmonograph.core;

/**
 * Gemeinsame Schnittstelle aller Kurvenerzeuger (Modi): Harmonograph
 * ({@link Machine}), Epizykel ({@link Epicycles}), Spirograph
 * ({@link Spirograph}), Maurer-Rose ({@link Maurer}) und Thomas-Attraktor ({@link Thomas}). PathTracer, Analysis, Vorschau, PNG, SVG und Video
 * arbeiten nur mit dieser Schnittstelle.
 *
 * Koordinaten wie im Harmonographen: Ursprung = Drehmitte der Zeichenfläche,
 * y nach unten, Zeit t in Minuten, Drehzahlen in Umdrehungen pro Minute.
 */
public abstract class Generator {
  /** Modusnamen im Parameter-JSON (machine.mode); fehlt das Feld, gilt "harmonograph". */
  public static final String HARMONOGRAPH = "harmonograph", SPIROGRAPH = "spirograph", EPICYCLES = "epicycles",
    MAURER = "maurer", THOMAS = "thomas";
  public static final String[] MODES = { HARMONOGRAPH, SPIROGRAPH, EPICYCLES, MAURER, THOMAS };

  /**
   * Drehtisch (Rotary): Die Zeichenfläche dreht mit canvasRpm um ihre Mitte,
   * die zugleich Bildmitte ist. Die Mechanik steht um (tableOffsetX,
   * tableOffsetY) neben dieser Drehmitte. Der Harmonograph nutzt nur canvasRpm;
   * seine Lage zur Drehmitte bestimmt dort die Basis (offsetX/offsetY).
   */
  public double canvasRpm, tableOffsetX, tableOffsetY;
  /** Drehwinkel der Zeichenfläche bei der letzten Berechnung (Radiant). */
  public double lastCanvasAngle;

  /**
   * Punkt (x, y) der Mechanik zur Zeit t in Koordinaten der Zeichenfläche:
   * verschieben um den Tisch-Versatz, dann wie im Original um +phiC drehen.
   */
  public void toCanvas(double x, double y, double t, double[] out) {
    x += tableOffsetX;
    y += tableOffsetY;
    double phiC = 2 * Math.PI * canvasRpm * t;
    lastCanvasAngle = phiC;
    if (phiC == 0) { out[0] = x; out[1] = y; return; }
    double c = Math.cos(phiC), s = Math.sin(phiC);
    out[0] = x * c - y * s;
    out[1] = x * s + y * c;
  }

  /** Abstand des Tisch-Versatzes von der Drehmitte (für reach()). */
  protected double tableReach() { return Math.hypot(tableOffsetX, tableOffsetY); }

  /**
   * Stiftposition auf der Zeichenfläche zur Zeit t.
   * @return false, wenn die Stellung mechanisch unmöglich ist (Stift abheben)
   */
  public abstract boolean penOnCanvas(double t, double[] out);

  /**
   * Nächste Ecke des Pfads nach der Zeit t (echt größer als t), an der der
   * PathTracer einen Punkt setzen muss, damit sie nicht abgerundet wird.
   * Glatte Kurven haben keine: Standard +unendlich.
   */
  public double nextBreak(double t) { return Double.POSITIVE_INFINITY; }

  /** Größter Betrag der Drehzahlen (für die Schrittweite). */
  public abstract double maxAbsRpm();

  /** Periode in Minuten oder maxMinutes, wenn es keine kurze gemeinsame Periode gibt. */
  public abstract double period(double maxMinutes);

  /** Grobe obere Schranke des Abstands vom Ursprung (nur für die Schrittweite der Analyse). */
  public abstract double reach();

  /**
   * Gemeinsame Periode mehrerer Drehzahlen: kgV der Einzelperioden 1/|n|
   * (Drehzahlen rational genähert). Drehzahl 0 zählt nicht.
   */
  public static double periodOf(double[] rpms, double maxMinutes) {
    long num = 0, den = 0; // Periode = num/den
    for (double n : rpms) {
      if (Math.abs(n) < 1e-9) continue;
      long[] pq = rational(Math.abs(n), 1e-6, 100000);
      if (pq == null) return maxMinutes;
      // Periode von n = p/q ist q/p
      long pn = pq[1], pd = pq[0];
      if (num == 0) { num = pn; den = pd; }
      else {
        num = lcm(num, pn);
        den = gcd(den, pd);
        if (num <= 0 || num > 1_000_000_000L) return maxMinutes;
      }
    }
    if (num == 0) return 1; // alles steht still
    double T = (double) num / den;
    return Math.min(T, maxMinutes);
  }

  static long gcd(long a, long b) { while (b != 0) { long t = a % b; a = b; b = t; } return Math.abs(a); }
  static long lcm(long a, long b) { return a / gcd(a, b) * b; }

  /** Kettenbruch-Näherung x ≈ p/q mit relativer Toleranz. */
  static long[] rational(double x, double tol, long maxDen) {
    long p0 = 0, q0 = 1, p1 = 1, q1 = 0;
    double v = x;
    for (int i = 0; i < 64; i++) {
      long a = (long) Math.floor(v);
      long p2 = a * p1 + p0, q2 = a * q1 + q0;
      if (q2 > maxDen) break;
      p0 = p1; q0 = q1; p1 = p2; q1 = q2;
      if (Math.abs(x - (double) p1 / q1) <= tol * Math.max(1, x)) return new long[] { p1, q1 };
      double frac = v - a;
      if (frac < 1e-12) break;
      v = 1 / frac;
    }
    if (q1 != 0 && Math.abs(x - (double) p1 / q1) <= tol * Math.max(1, x)) return new long[] { p1, q1 };
    return null;
  }
}
