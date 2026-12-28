package harmonograph.core;
/**
 * Runs along the curve with an adaptive step size (concept section 3, points 6 and 7).
 *
 * Each call of next() returns the next point in world coordinates with its
 * attributes. A segment is at most maxSeg long (world coordinates), so that
 * the curve stays smooth in the target raster.
 */
public class PathTracer {
  final Generator m;
  public final double T;
  final double maxSeg, dtMax, dtMin;
  double dt;
  boolean started, done;

  // output of the last next()
  public double x, y, t, len, speed, curvature;
  /** true: the point is connected to the previous one (draw a segment). */
  public boolean connected;
  public long points, gaps;

  private boolean hasPrev;
  private double dirX, dirY;
  private boolean hasDir;
  private final double[] q = new double[2];

  public PathTracer(Generator m, double period, double maxSeg) {
    this.m = m;
    this.T = period;
    this.maxSeg = maxSeg;
    // at most 1/256 revolution of the fastest axis per step
    this.dtMax = 1.0 / (m.maxAbsRpm() * 256.0);
    this.dtMin = dtMax * 1e-7;
    this.dt = dtMax / 16;
  }

  public boolean isDone() { return done; }
  public double progress() { return T <= 0 ? 1 : Math.min(1, t / T); }

  public boolean next() {
    if (done) return false;
    if (!started) {
      started = true;
      t = 0;
      if (m.penOnCanvas(0, q)) {
        x = q[0]; y = q[1];
        hasPrev = true; connected = false; points++;
        return true;
      }
      hasPrev = false;
    }
    double step = dt;
    while (true) {
      if (t >= T) { done = true; return false; }
      double tn = Math.min(t + step, T);
      double nb = m.nextBreak(t); // hit the corner (Maurer rose) exactly
      if (nb > t && nb < tn) tn = nb;
      boolean valid = m.penOnCanvas(tn, q);
      if (!valid) {
        // mechanically impossible position: lift the pen, keep going
        if (hasPrev) gaps++;
        hasPrev = false; hasDir = false;
        t = tn;
        step = dtMax;
        continue;
      }
      if (!hasPrev) {
        t = tn; x = q[0]; y = q[1];
        hasPrev = true; connected = false; points++;
        dt = dtMax / 16;
        return true;
      }
      double dx = q[0] - x, dy = q[1] - y;
      double dist = Math.sqrt(dx * dx + dy * dy);
      if (dist > maxSeg && step > dtMin) { step *= 0.5; continue; }

      // accept the point
      double ux = 0, uy = 0;
      if (dist > 0) { ux = dx / dist; uy = dy / dist; }
      if (hasDir && dist > 0) {
        double cross = dirX * uy - dirY * ux, dot = dirX * ux + dirY * uy;
        curvature = Math.abs(Math.atan2(cross, dot)) / dist;
      } else curvature = 0;
      if (dist > 0) { dirX = ux; dirY = uy; hasDir = true; }
      speed = dist / (tn - t);
      len += dist;
      t = tn; x = q[0]; y = q[1];
      connected = true;
      points++;
      dt = dist < maxSeg * 0.35 ? Math.min(step * 1.6, dtMax) : step;
      return true;
    }
  }
}
