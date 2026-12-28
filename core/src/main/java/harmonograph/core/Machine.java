package harmonograph.core;

/**
 * Mechanism of the drawing machine (concept section 3). Shared core for
 * desktop and Android: no JSON and no Processing, values as fields.
 *
 * Coordinates: units as on htmlspirograph.com, origin = centre of rotation of
 * the drawing surface, y points DOWN as in the original (screen coordinates).
 * Time t in minutes, angles in radians.
 *
 * Checked against the source of htmlspirograph.com (calc() in the page): the
 * original increases every angle by "rota" degrees per step. With speedRpm = rota
 * and t = steps/360, penOnCanvas() gives the same points (deviation below
 * 1e-4 units over 3000 steps for all 100 gallery presets).
 */
public class Machine extends Generator {
  public double offsetX, offsetY, handDistance;
  public double leftRpm, leftArm1, leftArm2, leftOffsetRad;
  public double rightRpm, rightArm1, rightArm2, rightExt;

  /** Intermediate results of the last computation (for the machine overlay). */
  public final double[] lastL = new double[2], lastR = new double[2];
  public final double[] lastPL = new double[2], lastPR = new double[2];
  public final double[] lastJ = new double[2], lastS = new double[2];

  /**
   * Pen position on the drawing surface (already rotated by +phiC).
   * @return false if the position is mechanically impossible (circles do not intersect)
   */
  @Override
  public boolean penOnCanvas(double t, double[] out) {
    final double TWO_PI = Math.PI * 2;
    double lx = offsetX - handDistance / 2, ly = offsetY;
    double rx = offsetX + handDistance / 2, ry = offsetY;
    double phiL = TWO_PI * leftRpm * t + leftOffsetRad;
    double phiR = TWO_PI * rightRpm * t;
    double plx = lx + leftArm1 * Math.cos(phiL), ply = ly + leftArm1 * Math.sin(phiL);
    double prx = rx + rightArm1 * Math.cos(phiR), pry = ry + rightArm1 * Math.sin(phiR);

    lastL[0] = lx; lastL[1] = ly; lastR[0] = rx; lastR[1] = ry;
    lastPL[0] = plx; lastPL[1] = ply; lastPR[0] = prx; lastPR[1] = pry;

    // intersection of the circles (PL, a2L) and (PR, a2R)
    double dx = prx - plx, dy = pry - ply;
    double d2 = dx * dx + dy * dy;
    double d = Math.sqrt(d2);
    if (d < 1e-12 || d > leftArm2 + rightArm2 || d < Math.abs(leftArm2 - rightArm2)) return false;
    double a = (leftArm2 * leftArm2 - rightArm2 * rightArm2 + d2) / (2 * d);
    double h2 = leftArm2 * leftArm2 - a * a;
    double h = h2 > 0 ? Math.sqrt(h2) : 0;
    double mx = plx + a * dx / d, my = ply + a * dy / d;
    // always the same solution as in the original: left of the vector PL->PR (y down)
    double jx = mx - h * dy / d, jy = my + h * dx / d;
    lastJ[0] = jx; lastJ[1] = jy;

    // pen: extension of the right arm 2 beyond the joint
    double ex = jx - prx, ey = jy - pry;
    double el = Math.sqrt(ex * ex + ey * ey);
    double sx = jx + rightExt * ex / el, sy = jy + rightExt * ey / el;
    lastS[0] = sx; lastS[1] = sy;

    // the drawing surface turns with phiC; as in the original (na + Crot) the
    // pen point is rotated by +phiC into drawing-surface coordinates.
    double phiC = TWO_PI * canvasRpm * t;
    lastCanvasAngle = phiC;
    double c = Math.cos(phiC), s = Math.sin(phiC);
    out[0] = sx * c - sy * s;
    out[1] = sx * s + sy * c;
    return true;
  }

  /** Largest absolute speed (for the step size). */
  @Override
  public double maxAbsRpm() {
    double m = Math.max(Math.abs(leftRpm), Math.max(Math.abs(rightRpm), Math.abs(canvasRpm)));
    return m < 1e-9 ? 1 : m;
  }

  /**
   * Period in minutes: LCM of the single periods 1/|n| (speeds approximated rationally).
   * Returns maxMinutes if there is no short common period.
   */
  @Override
  public double period(double maxMinutes) {
    return periodOf(new double[] { leftRpm, rightRpm, canvasRpm }, maxMinutes);
  }

  @Override
  public double reach() {
    return Math.abs(offsetX) + Math.abs(offsetY) + handDistance
      + rightArm1 + rightArm2 + Math.abs(rightExt);
  }
}
