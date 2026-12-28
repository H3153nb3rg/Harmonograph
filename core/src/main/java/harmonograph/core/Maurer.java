package harmonograph.core;

/**
 * Maurer rose: the points
 *
 *   P_k = R · sin(n·θ_k) · (cos θ_k, sin θ_k),   θ_k = k·d (degrees),
 *
 * lie on the rose r = sin(n·θ), and the pen joins them in order with straight lines. The figure
 * closes as soon as k·d is a multiple of the rose period (360°, or
 * 180° if n is odd; for a fractional n = p/q correspondingly q times
 * longer). For whole n and d that makes 360/gcd(d, 360) lines.
 *
 * Optionally the pen then traces the rose itself. Both parts
 * start and end at the origin (θ = 0), so the path stays closed.
 *
 * Time: one pass (the line figure, then the rose if enabled) takes 1/speedRpm
 * minutes, the line figure at constant pen speed. A negative
 * speed runs the path backwards. nextBreak() reports the corners so that
 * the PathTracer hits them exactly and does not round them off.
 */
public class Maurer extends Generator {
  /** Protection against nonsensical values: at most this many lines. */
  public static final int MAX_STEPS = 20000;

  public final double n, d, radius, speedRpm;
  public final boolean showRose;
  /** Number of lines until the figure closes. */
  public final int steps;
  /** Rose period in radians (π·q or 2π·q). */
  public final double rosePeriod;

  private final double[] vx, vy, cum; // corner points and arc length up to corner k
  private final double lineLen, roseLen, total;
  private final double[] breakU;      // corners as arc length in running direction (ascending)
  private final double roseSamples;

  public Maurer(double n, double d, double radius, double speedRpm, boolean showRose) {
    this.n = n;
    this.d = d;
    this.radius = radius;
    this.speedRpm = speedRpm;
    this.showRose = showRose;

    // rose period: n = p/q reduced; if p and q are both odd, π·q is enough
    long q = 1, p = 0;
    long[] pq = rational(Math.abs(n), 1e-9, 1000);
    if (pq != null) { p = pq[0]; q = pq[1]; }
    boolean half = pq != null && p != 0 && (p % 2 != 0) && (q % 2 != 0);
    double periodDeg = (half ? 180.0 : 360.0) * q;
    rosePeriod = Math.toRadians(periodDeg);

    // lines until closing: smallest k with k·d = multiple of the period
    int s;
    long[] dq = Math.abs(d) < 1e-12 ? null : rational(Math.abs(d) / periodDeg, 1e-9, MAX_STEPS);
    if (Math.abs(d) < 1e-12) s = 1;
    else if (dq != null) s = (int) Math.max(1, dq[1]);
    else s = 3600; // no short period: open figure with 3600 lines
    steps = s;

    vx = new double[s + 1];
    vy = new double[s + 1];
    cum = new double[s + 1];
    for (int k = 0; k <= s; k++) {
      double th = Math.toRadians(k * d);
      double r = radius * Math.sin(n * th);
      vx[k] = r * Math.cos(th);
      vy[k] = r * Math.sin(th);
      if (k > 0) cum[k] = cum[k - 1] + Math.hypot(vx[k] - vx[k - 1], vy[k] - vy[k - 1]);
    }
    lineLen = cum[s];

    // length of the rose, numerically
    roseSamples = Math.min(400000, 2000.0 * q * Math.max(1, Math.abs(n)));
    double rl = 0, px = 0, py = 0;
    if (showRose) {
      int m = (int) roseSamples;
      for (int i = 1; i <= m; i++) {
        double th = rosePeriod * i / m, r = radius * Math.sin(n * th);
        double x = r * Math.cos(th), y = r * Math.sin(th);
        rl += Math.hypot(x - px, y - py);
        px = x; py = y;
      }
    }
    roseLen = rl;
    total = lineLen + roseLen;

    // corners in running direction, as arc length 0..total
    breakU = new double[s + 2];
    for (int k = 0; k <= s; k++) breakU[k] = speedRpm >= 0 ? cum[k] : total - cum[s - k];
    breakU[s + 1] = total;
    java.util.Arrays.sort(breakU);
  }

  /** Corner k of the figure (before the turntable), k = 0..steps. */
  public double vertexX(int k) { return vx[k]; }
  public double vertexY(int k) { return vy[k]; }

  /** Point of the rose at angle th (radians), before the turntable. */
  public void rosePoint(double th, double[] out) {
    double r = radius * Math.sin(n * th);
    out[0] = r * Math.cos(th);
    out[1] = r * Math.sin(th);
  }

  /** Arc length 0..total in running direction at time t. */
  private double arc(double t) {
    double s = t * Math.abs(speedRpm);
    double u = (s - Math.floor(s)) * total;
    return speedRpm >= 0 ? u : total - u;
  }

  /** Pen position at arc length u (before the turntable). */
  public void pointAt(double u, double[] out) {
    if (total <= 0) { out[0] = vx[0]; out[1] = vy[0]; return; }
    if (u < lineLen || roseLen <= 0) {
      u = Math.max(0, Math.min(lineLen, u));
      // largest k with cum[k] <= u
      int lo = 0, hi = steps;
      while (hi - lo > 1) { int mid = (lo + hi) >>> 1; if (cum[mid] <= u) lo = mid; else hi = mid; }
      double seg = cum[lo + 1] - cum[lo], f = seg > 0 ? (u - cum[lo]) / seg : 0;
      out[0] = vx[lo] + (vx[lo + 1] - vx[lo]) * f;
      out[1] = vy[lo] + (vy[lo + 1] - vy[lo]) * f;
      return;
    }
    rosePoint((u - lineLen) / roseLen * rosePeriod, out);
  }

  /** Share of a pass's time spent on the line figure. */
  public double lineShare() { return total > 0 ? lineLen / total : 1; }

  @Override
  public boolean penOnCanvas(double t, double[] out) {
    pointAt(arc(t), out);
    toCanvas(out[0], out[1], t, out);
    return true;
  }

  @Override
  public double nextBreak(double t) {
    if (total <= 0 || speedRpm == 0) return Double.POSITIVE_INFINITY;
    double sp = Math.abs(speedRpm), s = t * sp, c = Math.floor(s);
    double u = (s - c) * total, eps = 1e-9 * total;
    int lo = 0, hi = breakU.length; // first breakU > u + eps
    while (lo < hi) { int mid = (lo + hi) >>> 1; if (breakU[mid] > u + eps) hi = mid; else lo = mid + 1; }
    double sNext = lo < breakU.length && breakU[lo] < total ? c + breakU[lo] / total : c + 1;
    return sNext / sp;
  }

  @Override
  public double maxAbsRpm() {
    // step size fine enough that neither corners (via nextBreak) nor rose petals are skipped
    // lines need no minimum number of points (corners come via nextBreak, length via maxSeg)
    double per = Math.max(1, Math.max(steps / 256.0, showRose ? roseSamples / 64.0 : 0));
    double m = Math.max(Math.abs(speedRpm) * per, Math.abs(canvasRpm));
    return m < 1e-9 ? 1 : m;
  }

  @Override
  public double period(double maxMinutes) {
    return periodOf(new double[] { speedRpm, canvasRpm }, maxMinutes);
  }

  @Override
  public double reach() {
    return tableReach() + Math.abs(radius);
  }
}
