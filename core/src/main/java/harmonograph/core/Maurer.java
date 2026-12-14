package harmonograph.core;

/**
 * Maurer-Rose: Auf der Rose r = sin(n·θ) liegen die Punkte
 *
 *   P_k = R · sin(n·θ_k) · (cos θ_k, sin θ_k),   θ_k = k·d (Grad),
 *
 * und der Stift verbindet sie der Reihe nach mit geraden Linien. Die Figur
 * schließt sich, sobald k·d ein Vielfaches der Rosenperiode ist (360° bzw.
 * 180°, wenn n ungerade ist; bei gebrochenem n = p/q entsprechend q-mal
 * länger). Für ganze n und d sind das 360/ggT(d, 360) Linien.
 *
 * Optional zeichnet der Stift danach die Rose selbst nach. Beide Teile
 * beginnen und enden im Ursprung (θ = 0), der Pfad bleibt also geschlossen.
 *
 * Zeit: Ein Durchlauf (Linienzug, ggf. danach die Rose) dauert 1/speedRpm
 * Minuten, der Linienzug mit gleichmäßiger Stiftgeschwindigkeit. Negative
 * Drehzahl läuft den Pfad rückwärts ab. Die Ecken meldet nextBreak(), damit
 * der PathTracer sie genau trifft und nicht abrundet.
 */
public class Maurer extends Generator {
  /** Schutz vor unsinnigen Werten: so viele Linien höchstens. */
  public static final int MAX_STEPS = 20000;

  public final double n, d, radius, speedRpm;
  public final boolean showRose;
  /** Anzahl der Linien bis zum Schließen der Figur. */
  public final int steps;
  /** Rosenperiode in Radiant (π·q oder 2π·q). */
  public final double rosePeriod;

  private final double[] vx, vy, cum; // Eckpunkte und Bogenlänge bis Eckpunkt k
  private final double lineLen, roseLen, total;
  private final double[] breakU;      // Eckpunkte als Bogenlänge in Laufrichtung (aufsteigend)
  private final double roseSamples;

  public Maurer(double n, double d, double radius, double speedRpm, boolean showRose) {
    this.n = n;
    this.d = d;
    this.radius = radius;
    this.speedRpm = speedRpm;
    this.showRose = showRose;

    // Rosenperiode: n = p/q gekürzt; sind p und q beide ungerade, reicht π·q
    long q = 1, p = 0;
    long[] pq = rational(Math.abs(n), 1e-9, 1000);
    if (pq != null) { p = pq[0]; q = pq[1]; }
    boolean half = pq != null && p != 0 && (p % 2 != 0) && (q % 2 != 0);
    double periodDeg = (half ? 180.0 : 360.0) * q;
    rosePeriod = Math.toRadians(periodDeg);

    // Linien bis zum Schließen: kleinstes k mit k·d = Vielfaches der Periode
    int s;
    long[] dq = Math.abs(d) < 1e-12 ? null : rational(Math.abs(d) / periodDeg, 1e-9, MAX_STEPS);
    if (Math.abs(d) < 1e-12) s = 1;
    else if (dq != null) s = (int) Math.max(1, dq[1]);
    else s = 3600; // keine kurze Periode: offene Figur mit 3600 Linien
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

    // Länge der Rose numerisch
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

    // Ecken in Laufrichtung, als Bogenlänge 0..total
    breakU = new double[s + 2];
    for (int k = 0; k <= s; k++) breakU[k] = speedRpm >= 0 ? cum[k] : total - cum[s - k];
    breakU[s + 1] = total;
    java.util.Arrays.sort(breakU);
  }

  /** Eckpunkt k der Figur (vor Drehtisch), k = 0..steps. */
  public double vertexX(int k) { return vx[k]; }
  public double vertexY(int k) { return vy[k]; }

  /** Punkt der Rose beim Winkel th (Radiant), vor Drehtisch. */
  public void rosePoint(double th, double[] out) {
    double r = radius * Math.sin(n * th);
    out[0] = r * Math.cos(th);
    out[1] = r * Math.sin(th);
  }

  /** Bogenlänge 0..total in Laufrichtung zur Zeit t. */
  private double arc(double t) {
    double s = t * Math.abs(speedRpm);
    double u = (s - Math.floor(s)) * total;
    return speedRpm >= 0 ? u : total - u;
  }

  /** Stiftlage bei Bogenlänge u (vor Drehtisch). */
  public void pointAt(double u, double[] out) {
    if (total <= 0) { out[0] = vx[0]; out[1] = vy[0]; return; }
    if (u < lineLen || roseLen <= 0) {
      u = Math.max(0, Math.min(lineLen, u));
      // größtes k mit cum[k] <= u
      int lo = 0, hi = steps;
      while (hi - lo > 1) { int mid = (lo + hi) >>> 1; if (cum[mid] <= u) lo = mid; else hi = mid; }
      double seg = cum[lo + 1] - cum[lo], f = seg > 0 ? (u - cum[lo]) / seg : 0;
      out[0] = vx[lo] + (vx[lo + 1] - vx[lo]) * f;
      out[1] = vy[lo] + (vy[lo + 1] - vy[lo]) * f;
      return;
    }
    rosePoint((u - lineLen) / roseLen * rosePeriod, out);
  }

  /** Anteil der Zeit eines Durchlaufs, der auf den Linienzug entfällt. */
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
    int lo = 0, hi = breakU.length; // erstes breakU > u + eps
    while (lo < hi) { int mid = (lo + hi) >>> 1; if (breakU[mid] > u + eps) hi = mid; else lo = mid + 1; }
    double sNext = lo < breakU.length && breakU[lo] < total ? c + breakU[lo] / total : c + 1;
    return sNext / sp;
  }

  @Override
  public double maxAbsRpm() {
    // Schrittweite so fein, dass weder Ecken (über nextBreak) noch Rosenblätter übersprungen werden
    // Linien brauchen keine Mindestzahl an Punkten (Ecken kommen über nextBreak, Länge über maxSeg)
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
