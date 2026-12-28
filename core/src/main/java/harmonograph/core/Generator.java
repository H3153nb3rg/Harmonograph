package harmonograph.core;

/**
 * Common interface of all curve generators (modes): harmonograph
 * ({@link Machine}), epicycles ({@link Epicycles}), spirograph
 * ({@link Spirograph}), Maurer rose ({@link Maurer}) and Thomas attractor ({@link Thomas}). PathTracer, Analysis, preview, PNG, SVG and video
 * work with this interface only.
 *
 * Coordinates as in the harmonograph: origin = centre of rotation of the drawing surface,
 * y points down, time t in minutes, speeds in revolutions per minute.
 */
public abstract class Generator {
  /** Mode names in the parameter JSON (machine.mode); without the field, "harmonograph" applies. */
  public static final String HARMONOGRAPH = "harmonograph", SPIROGRAPH = "spirograph", EPICYCLES = "epicycles",
    MAURER = "maurer", THOMAS = "thomas";
  public static final String[] MODES = { HARMONOGRAPH, SPIROGRAPH, EPICYCLES, MAURER, THOMAS };

  /**
   * Turntable (rotary): the drawing surface turns at canvasRpm around its centre,
   * which is also the image centre. The mechanism stands at (tableOffsetX,
   * tableOffsetY) next to this centre of rotation. The harmonograph uses canvasRpm only;
   * there its base (offsetX/offsetY) sets the position relative to the centre of rotation.
   */
  public double canvasRpm, tableOffsetX, tableOffsetY;
  /** Rotation angle of the drawing surface at the last computation (radians). */
  public double lastCanvasAngle;

  /**
   * Point (x, y) of the mechanism at time t in drawing-surface coordinates:
   * shift by the table offset, then rotate by +phiC as in the original.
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

  /** Distance of the table offset from the centre of rotation (for reach()). */
  protected double tableReach() { return Math.hypot(tableOffsetX, tableOffsetY); }

  /**
   * Pen position on the drawing surface at time t.
   * @return false if the position is mechanically impossible (lift the pen)
   */
  public abstract boolean penOnCanvas(double t, double[] out);

  /**
   * Next corner of the path after time t (strictly greater than t) where the
   * PathTracer must place a point so that the corner is not rounded off.
   * Smooth curves have none: default +infinity.
   */
  public double nextBreak(double t) { return Double.POSITIVE_INFINITY; }

  /** Largest absolute speed (for the step size). */
  public abstract double maxAbsRpm();

  /** Period in minutes, or maxMinutes if there is no short common period. */
  public abstract double period(double maxMinutes);

  /** Rough upper bound of the distance from the origin (only for the analysis step size). */
  public abstract double reach();

  /**
   * Common period of several speeds: LCM of the single periods 1/|n|
   * (speeds approximated rationally). Speed 0 does not count.
   */
  public static double periodOf(double[] rpms, double maxMinutes) {
    long num = 0, den = 0; // period = num/den
    for (double n : rpms) {
      if (Math.abs(n) < 1e-9) continue;
      long[] pq = rational(Math.abs(n), 1e-6, 100000);
      if (pq == null) return maxMinutes;
      // period of n = p/q is q/p
      long pn = pq[1], pd = pq[0];
      if (num == 0) { num = pn; den = pd; }
      else {
        num = lcm(num, pn);
        den = gcd(den, pd);
        if (num <= 0 || num > 1_000_000_000L) return maxMinutes;
      }
    }
    if (num == 0) return 1; // everything stands still
    double T = (double) num / den;
    return Math.min(T, maxMinutes);
  }

  static long gcd(long a, long b) { while (b != 0) { long t = a % b; a = b; b = t; } return Math.abs(a); }
  static long lcm(long a, long b) { return a / gcd(a, b) * b; }

  /** Continued-fraction approximation x ≈ p/q with relative tolerance. */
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
