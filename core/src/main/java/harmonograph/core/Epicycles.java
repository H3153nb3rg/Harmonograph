package harmonograph.core;

/**
 * Epicycles (Fourier circles): N chained pointers; circle k has radius r_k,
 * turns at f_k revolutions per minute and starts at angle phi_k.
 *
 *   pen(t) = sum_k r_k * (cos(2 pi f_k t + phi_k), sin(2 pi f_k t + phi_k))
 *
 * The curve is closed when all frequency ratios are rational;
 * if all f_k = 1 (mod s), the picture has s-fold rotational symmetry.
 * The spirograph is the special case with two circles ({@link Spirograph}).
 */
public class Epicycles extends Generator {
  public double[] radius = new double[0], rpm = new double[0], phaseRad = new double[0];

  /** Joints of the last computation in mechanism coordinates (before the turntable): centre, end of circle 1, ..., pen (x,y each). */
  public double[] lastJoints = new double[2];

  public Epicycles() {}

  public Epicycles(double[] radius, double[] rpm, double[] phaseRad) {
    set(radius, rpm, phaseRad);
  }

  public void set(double[] radius, double[] rpm, double[] phaseRad) {
    this.radius = radius.clone();
    this.rpm = rpm.clone();
    this.phaseRad = phaseRad.clone();
    lastJoints = new double[2 * (radius.length + 1)];
  }

  public int count() { return radius.length; }

  @Override
  public boolean penOnCanvas(double t, double[] out) {
    final double TWO_PI = Math.PI * 2;
    double x = 0, y = 0;
    if (lastJoints.length != 2 * (radius.length + 1)) lastJoints = new double[2 * (radius.length + 1)];
    lastJoints[0] = 0; lastJoints[1] = 0;
    for (int k = 0; k < radius.length; k++) {
      double a = TWO_PI * rpm[k] * t + phaseRad[k];
      x += radius[k] * Math.cos(a);
      y += radius[k] * Math.sin(a);
      lastJoints[2 * k + 2] = x; lastJoints[2 * k + 3] = y;
    }
    toCanvas(x, y, t, out); // turntable (no rotation and no offset: unchanged)
    return true;
  }

  @Override
  public double maxAbsRpm() {
    double m = 0;
    for (int k = 0; k < rpm.length; k++) if (radius[k] != 0) m = Math.max(m, Math.abs(rpm[k]));
    m = Math.max(m, Math.abs(canvasRpm));
    return m < 1e-9 ? 1 : m;
  }

  @Override
  public double period(double maxMinutes) {
    double[] r = new double[rpm.length + 1];
    for (int k = 0; k < rpm.length; k++) r[k] = radius[k] != 0 ? rpm[k] : 0;
    r[rpm.length] = canvasRpm;
    return periodOf(r, maxMinutes);
  }

  @Override
  public double reach() {
    double s = tableReach();
    for (double r : radius) s += Math.abs(r);
    return s;
  }
}
