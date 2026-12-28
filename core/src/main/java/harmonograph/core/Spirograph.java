package harmonograph.core;

/**
 * Spirograph with a chain of gear wheels: wheel 1 rolls inside (hypotrochoid)
 * or outside (epitrochoid) a fixed ring with R teeth, wheel 2 rolls on
 * wheel 1 in the same way, and so on. The pen sits at distance d from the
 * centre of the last wheel. Lengths in tooth units.
 *
 * Each stage k needs its own drive: its centre orbits the centre of the
 * previous wheel at speed_k revolutions per minute, measured in the
 * co-rotating frame of the previous wheel. Rolling without slipping then gives
 * the wheel's own rotation (rho = radius of the previous wheel or the ring):
 *   inside:  psi_k = -(rho - r_k) / r_k * theta_k,  centre distance rho - r_k
 *   outside: psi_k = +(rho + r_k) / r_k * theta_k,  centre distance rho + r_k
 * Absolute angles: alpha_k = Phi_{k-1} + theta_k (position of the centre),
 * Phi_k = Phi_{k-1} + psi_k (rotation of the wheel). All angles are linear in t,
 * so the curve is a sum of n+1 pointers: hence the class extends
 * {@link Epicycles}. With one wheel this gives the classic hypo- or
 * epitrochoid:
 *   hypo: (R-r) e^{i th} + d e^{-i (R-r)/r th}
 *   epi:  (R+r) e^{i th} - d e^{ i (R+r)/r th}
 * (Pen offset by 180° when the last wheel is outside, as usual in the formula.)
 */
public class Spirograph extends Epicycles {
  public final double ringTeeth, penDistance;
  /** Teeth, position (true = outside) and drive per wheel, wheel 1 first. */
  public final double[] wheelTeeth, wheelRpm;
  public final boolean[] wheelEpi;

  /** Classic spirograph with one wheel. */
  public Spirograph(double ringTeeth, double wheelTeeth, double penDistance, boolean epi, double speedRpm) {
    this(ringTeeth, penDistance, new double[] { wheelTeeth }, new boolean[] { epi }, new double[] { speedRpm });
  }

  public Spirograph(double ringTeeth, double penDistance, double[] teeth, boolean[] epi, double[] rpm) {
    this.ringTeeth = ringTeeth;
    this.penDistance = penDistance;
    int n = teeth.length;
    wheelTeeth = new double[n];
    for (int k = 0; k < n; k++) wheelTeeth[k] = Math.max(1e-6, teeth[k]);
    wheelEpi = epi.clone();
    wheelRpm = rpm.clone();
    double[] rad = new double[n + 1], f = new double[n + 1], ph = new double[n + 1];
    double rho = ringTeeth, spin = 0; // radius and speed of the previous stage (the ring stands still)
    for (int k = 0; k < n; k++) {
      double r = wheelTeeth[k];
      rad[k] = epi[k] ? rho + r : rho - r;
      f[k] = spin + rpm[k];
      spin += (epi[k] ? (rho + r) / r : -(rho - r) / r) * rpm[k];
      rho = r;
    }
    rad[n] = penDistance;
    f[n] = spin;
    ph[n] = n > 0 && epi[n - 1] ? Math.PI : 0;
    set(rad, f, ph);
  }

  public int wheels() { return wheelTeeth.length; }

  /** Centre of wheel k (0-based) from the last computation, before the turntable. */
  public double wheelX(int k) { return lastJoints[2 * k + 2]; }
  public double wheelY(int k) { return lastJoints[2 * k + 3]; }
  /** Centre of the last wheel. */
  public double wheelX() { return wheelX(wheels() - 1); }
  public double wheelY() { return wheelY(wheels() - 1); }
}
