package harmonograph.core;

/**
 * Thomas-Attraktor (René Thomas, 1999), zyklisch symmetrisches System
 *
 *   dx/dτ = sin y − b·x,   dy/dτ = sin z − b·y,   dz/dτ = sin x − b·z.
 *
 * Für b um 0,2 ist die Bahn chaotisch und bleibt auf einem Gebilde mit
 * dreizähliger Symmetrie um die Raumdiagonale; kleines b lässt sie weiter
 * wandern, ab etwa b = 0,33 läuft sie in Grenzzyklen, ab b = 1 in einen Punkt.
 *
 * Die Bahn wird einmal mit RK4 (feste Schrittweite H) bis zur Länge duration
 * (Zeiteinheiten τ des Systems) berechnet und dann mit kubischer
 * Hermite-Interpolation (Ableitungen aus dem System) abgelesen. StrictMath
 * statt Math macht das Ergebnis auf allen Plattformen gleich, was bei einem
 * chaotischen System sonst nicht gilt.
 *
 * Projektion: die Mitte des Quaders um die Bahn liegt in der Bildmitte; Blickrichtung aus Azimut und Höhe, dazu Rollen in der
 * Bildebene; spinRpm dreht den Blick während des Zeichnens um die z-Achse.
 * Zeit: speed Zeiteinheiten τ pro Minute.
 */
public class Thomas extends Generator {
  public static final double H = 0.02;
  public static final double MAX_DURATION = 10000;

  public final double b, duration, scale, speed, azimuthDeg, elevationDeg, rollDeg, spinRpm;
  private final double[] p; // x,y,z je Stützstelle
  private final int count;
  private final double maxR3;
  /** Mitte des Quaders um die Bahn: liegt in der Bildmitte (manche Bahnen bleiben auf einer Seite). */
  public final double cx, cy, cz;

  /** Wie unten, ohne Vorlauf. */
  public Thomas(double b, double x0, double y0, double z0, double duration, double scale, double speed,
                double azimuthDeg, double elevationDeg, double rollDeg, double spinRpm) {
    this(b, x0, y0, z0, 0, duration, scale, speed, azimuthDeg, elevationDeg, rollDeg, spinRpm);
  }

  /** skip: Vorlauf in Zeiteinheiten, der nicht gezeichnet wird (der Weg vom Startpunkt zum Attraktor). */
  public Thomas(double b, double x0, double y0, double z0, double skip, double duration, double scale, double speed,
                double azimuthDeg, double elevationDeg, double rollDeg, double spinRpm) {
    this.b = b;
    this.duration = Math.max(H, Math.min(MAX_DURATION, duration));
    this.scale = scale;
    this.speed = speed;
    this.azimuthDeg = azimuthDeg;
    this.elevationDeg = elevationDeg;
    this.rollDeg = rollDeg;
    this.spinRpm = spinRpm;
    count = (int) Math.ceil(this.duration / H) + 1;
    p = new double[3 * count];
    double x = x0, y = y0, z = z0;
    double[] lo = { Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE }, hi = { -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE };
    double[] k = new double[12];
    int pre = (int) Math.round(Math.max(0, Math.min(MAX_DURATION, skip)) / H);
    for (int i = -pre; i < count; i++) {
      if (i >= 0) {
        p[3 * i] = x; p[3 * i + 1] = y; p[3 * i + 2] = z;
        for (int j = 0; j < 3; j++) { lo[j] = Math.min(lo[j], p[3 * i + j]); hi[j] = Math.max(hi[j], p[3 * i + j]); }
      }
      // RK4
      f(x, y, z, k, 0);
      f(x + H / 2 * k[0], y + H / 2 * k[1], z + H / 2 * k[2], k, 3);
      f(x + H / 2 * k[3], y + H / 2 * k[4], z + H / 2 * k[5], k, 6);
      f(x + H * k[6], y + H * k[7], z + H * k[8], k, 9);
      x += H / 6 * (k[0] + 2 * k[3] + 2 * k[6] + k[9]);
      y += H / 6 * (k[1] + 2 * k[4] + 2 * k[7] + k[10]);
      z += H / 6 * (k[2] + 2 * k[5] + 2 * k[8] + k[11]);
      if (!(Math.abs(x) < 1e6 && Math.abs(y) < 1e6 && Math.abs(z) < 1e6)) { x = y = z = 0; }
    }
    cx = (lo[0] + hi[0]) / 2; cy = (lo[1] + hi[1]) / 2; cz = (lo[2] + hi[2]) / 2;
    maxR3 = Math.sqrt(Math.pow(hi[0] - lo[0], 2) + Math.pow(hi[1] - lo[1], 2) + Math.pow(hi[2] - lo[2], 2)) / 2;
  }

  private void f(double x, double y, double z, double[] out, int o) {
    out[o] = StrictMath.sin(y) - b * x;
    out[o + 1] = StrictMath.sin(z) - b * y;
    out[o + 2] = StrictMath.sin(x) - b * z;
  }

  /** Punkt der Bahn zur Systemzeit tau (0..duration) im Raum. */
  public void point3(double tau, double[] out) {
    tau = Math.max(0, Math.min(duration, tau));
    int i = Math.min(count - 2, (int) (tau / H));
    double s = (tau - i * H) / H;
    int a = 3 * i, c = 3 * i + 3;
    f(p[a], p[a + 1], p[a + 2], d0, 0);
    f(p[c], p[c + 1], p[c + 2], d1, 0);
    double s2 = s * s, s3 = s2 * s;
    double h00 = 2 * s3 - 3 * s2 + 1, h10 = s3 - 2 * s2 + s, h01 = -2 * s3 + 3 * s2, h11 = s3 - s2;
    for (int j = 0; j < 3; j++) out[j] = h00 * p[a + j] + h10 * H * d0[j] + h01 * p[c + j] + h11 * H * d1[j];
  }

  /** Raumpunkt (x,y,z), bezogen auf die Mitte (cx,cy,cz), auf die Bildebene zur Zeit t (Minuten), vor Drehtisch, in Weltkoordinaten. */
  public void project(double x, double y, double z, double t, double[] out) {
    x -= cx; y -= cy; z -= cz;
    double az = Math.toRadians(azimuthDeg) + 2 * Math.PI * spinRpm * t, el = Math.toRadians(elevationDeg);
    double ca = Math.cos(az), sa = Math.sin(az), ce = Math.cos(el), se = Math.sin(el);
    // Bildachsen: u waagrecht, v senkrecht zur Blickrichtung (ce·ca, ce·sa, se)
    double u = -sa * x + ca * y;
    double v = -se * ca * x - se * sa * y + ce * z;
    double r = Math.toRadians(rollDeg), cr = Math.cos(r), sr = Math.sin(r);
    // y nach unten: v nach oben zeigen lassen
    out[0] = scale * (cr * u - sr * v);
    out[1] = -scale * (sr * u + cr * v);
  }

  private final double[] tmp3 = new double[3], d0 = new double[3], d1 = new double[3];

  @Override
  public boolean penOnCanvas(double t, double[] out) {
    point3(t * Math.abs(speed), tmp3);
    project(tmp3[0], tmp3[1], tmp3[2], t, out);
    toCanvas(out[0], out[1], t, out);
    return true;
  }

  @Override
  public double maxAbsRpm() {
    // höchstens etwa 0,05 τ pro Schritt (die Bahn ist dort noch nahezu gerade)
    double m = Math.max(Math.abs(speed) / (0.05 * 256), Math.max(Math.abs(canvasRpm), Math.abs(spinRpm)));
    return m < 1e-9 ? 1 : m;
  }

  @Override
  public double period(double maxMinutes) {
    if (Math.abs(speed) < 1e-12) return Math.min(1, maxMinutes);
    return Math.min(duration / Math.abs(speed), maxMinutes);
  }

  @Override
  public double reach() {
    return tableReach() + Math.abs(scale) * Math.max(maxR3, 1e-6);
  }
}
