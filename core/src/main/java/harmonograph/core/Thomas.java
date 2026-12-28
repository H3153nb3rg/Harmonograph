package harmonograph.core;

/**
 * Thomas attractor (René Thomas, 1999), a cyclically symmetric system
 *
 *   dx/dτ = sin y − b·x,   dy/dτ = sin z − b·y,   dz/dτ = sin x − b·z.
 *
 * For b around 0.2 the orbit is chaotic and stays on a shape with
 * threefold symmetry around the space diagonal; a small b lets it wander
 * further, from about b = 0.33 it runs into limit cycles, from b = 1 into a point.
 *
 * The orbit is computed once with RK4 (fixed step H) up to the length duration
 * (time units τ of the system) and then read with cubic
 * Hermite interpolation (derivatives from the system). StrictMath
 * instead of Math makes the result the same on all platforms, which for a
 * chaotic system does not hold otherwise.
 *
 * Projection: the centre of the box around the orbit lies in the image centre; view direction from azimuth and elevation, plus roll in the
 * image plane; spinRpm turns the view around the z axis while drawing.
 * Time: speed time units τ per minute.
 */
public class Thomas extends Generator {
  public static final double H = 0.02;
  public static final double MAX_DURATION = 10000;

  public final double b, duration, scale, speed, azimuthDeg, elevationDeg, rollDeg, spinRpm;
  private final double[] p; // x,y,z per sample
  private final int count;
  private final double maxR3;
  /** Centre of the box around the orbit: lies in the image centre (some orbits stay on one side). */
  public final double cx, cy, cz;

  /** As below, without lead-in. */
  public Thomas(double b, double x0, double y0, double z0, double duration, double scale, double speed,
                double azimuthDeg, double elevationDeg, double rollDeg, double spinRpm) {
    this(b, x0, y0, z0, 0, duration, scale, speed, azimuthDeg, elevationDeg, rollDeg, spinRpm);
  }

  /** skip: lead-in in time units that is not drawn (the way from the start point to the attractor). */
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

  /** Point of the orbit at system time tau (0..duration) in space. */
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

  /** Space point (x,y,z), relative to the centre (cx,cy,cz), onto the image plane at time t (minutes), before the turntable, in world coordinates. */
  public void project(double x, double y, double z, double t, double[] out) {
    x -= cx; y -= cy; z -= cz;
    double az = Math.toRadians(azimuthDeg) + 2 * Math.PI * spinRpm * t, el = Math.toRadians(elevationDeg);
    double ca = Math.cos(az), sa = Math.sin(az), ce = Math.cos(el), se = Math.sin(el);
    // image axes: u horizontal, v perpendicular to the view direction (ce·ca, ce·sa, se)
    double u = -sa * x + ca * y;
    double v = -se * ca * x - se * sa * y + ce * z;
    double r = Math.toRadians(rollDeg), cr = Math.cos(r), sr = Math.sin(r);
    // y points down: make v point up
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
    // at most about 0.05 τ per step (the orbit is still nearly straight there)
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
