package harmonograph.core;

/**
 * Checks spirograph, epicycles, Maurer rose and Thomas attractor against the closed formulas of
 * hypo- and epitrochoids and against the computed period.
 * Usage: ModesTest (exit code 1 on failure)
 */
public class ModesTest {
  static int fail = 0;

  public static void main(String[] args) {
    double[] q = new double[2];
    // hypotrochoid R=105, r=36, d=30: closes after 36/gcd(105,36)=12 orbits
    check(new Spirograph(105, 36, 30, false, 1), false, 105, 36, 30, 12);
    // epitrochoid R=96, r=40, d=55: 40/gcd(96,40)=5 orbits
    check(new Spirograph(96, 40, 55, true, 1), true, 96, 40, 55, 5);
    // a slower drive only stretches time
    Spirograph slow = new Spirograph(96, 40, 55, true, 0.5);
    expect("Period at 0.5 RPM", slow.period(5000), 10, 1e-9);

    // epicycles with frequencies 1, -4, 6 (all = 1 mod 5): period 1, 5-fold symmetry
    Epicycles e = new Epicycles(new double[] { 200, 60, 25 }, new double[] { 1, -4, 6 }, new double[] { 0, 0.3, 1.1 });
    expect("Epicycles period", e.period(5000), 1, 1e-12);
    double[] p0 = new double[2], p1 = new double[2];
    for (int i = 0; i < 50; i++) {
      double t = i / 50.0 * e.period(5000);
      e.penOnCanvas(t, p0);
      e.penOnCanvas(t + 0.2, p1); // 1/5 period later = rotation by 72°
      double a = 2 * Math.PI / 5, c = Math.cos(a), s = Math.sin(a);
      expect("Symmetry x", p1[0], p0[0] * c - p0[1] * s, 1e-9);
      expect("Symmetry y", p1[1], p0[0] * s + p0[1] * c, 1e-9);
    }
    // a circle with radius 0 does not count for period and step size
    Epicycles z = new Epicycles(new double[] { 100, 0 }, new double[] { 2, 0.123456789 }, new double[] { 0, 0 });
    expect("Radius 0 ignored", z.period(5000), 0.5, 1e-12);
    // the analysis runs through and finds the expected radius
    Analysis an = Analysis.of(new Spirograph(105, 36, 30, false, 1), 5000);
    expect("maxRadius Hypo", an.maxRadius, 105 - 36 + 30, 1e-3);
    if (an.gaps != 0) { fail++; System.out.println("FAILED: gaps in the spirograph"); }

    // turntable: a circle at +1 RPM on a table at -1 RPM stands still on the paper
    Epicycles still = new Epicycles(new double[] { 120 }, new double[] { 1 }, new double[] { 0 });
    still.canvasRpm = -1;
    for (int i = 0; i < 20; i++) {
      still.penOnCanvas(i * 0.037, q);
      expect("Turntable still x", q[0], 120, 1e-9);
      expect("Turntable still y", q[1], 0, 1e-9);
    }
    // offset without own motion: the pen draws a circle with radius |offset|
    Epicycles off = new Epicycles(new double[] { 0 }, new double[] { 0 }, new double[] { 0 });
    off.canvasRpm = 0.5; off.tableOffsetX = 60; off.tableOffsetY = 80;
    expect("Offset period", off.period(5000), 2, 1e-12);
    for (int i = 0; i < 20; i++) {
      off.penOnCanvas(i * 0.11, q);
      expect("Offset radius", Math.hypot(q[0], q[1]), 100, 1e-9);
    }
    // the turntable lengthens the period: hypo 105/36 (12 min) with table 1/5 RPM -> lcm(12, 5) = 60
    Spirograph rot = new Spirograph(105, 36, 30, false, 1);
    rot.canvasRpm = 0.2;
    expect("Period with turntable", rot.period(5000), 60, 1e-9);

    // wheel chain: two wheels = three pointers; period and points against a direct computation
    Spirograph two = new Spirograph(96, 20, new double[] { 48, 18 }, new boolean[] { false, true }, new double[] { 1, 2 });
    for (int i = 0; i < 50; i++) {
      double t = i * 0.173, th1 = 2 * Math.PI * t, th2 = 2 * Math.PI * 2 * t;
      double phi1 = -(96 - 48) / 48.0 * th1;           // wheel 1 rolls inside the ring
      double a2 = phi1 + th2, phi2 = phi1 + (48 + 18) / 18.0 * th2; // wheel 2 outside on wheel 1
      double x = 48 * Math.cos(th1) + 66 * Math.cos(a2) + 20 * Math.cos(phi2 + Math.PI);
      double y = 48 * Math.sin(th1) + 66 * Math.sin(a2) + 20 * Math.sin(phi2 + Math.PI);
      two.penOnCanvas(t, q);
      expect("Wheel chain x", q[0], x, 1e-9);
      expect("Wheel chain y", q[1], y, 1e-9);
    }
    // one stage in the chain = classic spirograph
    Spirograph one = new Spirograph(105, 30, new double[] { 36 }, new boolean[] { false }, new double[] { 1 });
    expect("Chain with one wheel: period", one.period(5000), 12, 1e-9);

    // palette variants: "hell" (lighter) lifts dark palettes, complementary twice gives the original again
    Palette ink = new Palette();
    ink.setStops(new float[] { 0, 1 }, new int[] { 0x1b1b1b, 0x5a5a5a }, new float[] { 1, 0.6f });
    double l0 = ink.meanLightness();
    ink.applyVariant("hell");
    if (!(ink.meanLightness() > l0 + 0.15)) { fail++; System.out.println("FAILED: hell does not lighten"); }
    expect("Opacity unchanged", ink.a[1], 0.6f, 1e-6);
    Palette c = new Palette();
    c.setStops(new float[] { 0, 0.5f, 1 }, new int[] { 0xcc7755, 0x66aa88, 0x7788cc } /* im sRGB-Raum bleibend */, new float[] { 1, 1, 1 });
    String before = c.stopHex(0) + c.stopHex(1) + c.stopHex(2);
    c.applyVariant("original");
    expect("original unchanged", (c.stopHex(0) + c.stopHex(1) + c.stopHex(2)).equals(before) ? 0 : 1, 0, 0);
    c.applyVariant("komplementaer");
    if ((c.stopHex(0)).equals(before.substring(0, 7))) { fail++; System.out.println("FAILED: komplementaer changes nothing"); }
    c.applyVariant("komplementaer");
    for (int i = 0; i < 3; i++) {
      int want = Palette.parseHex(before.substring(7 * i, 7 * i + 7)), got = Palette.parseHex(c.stopHex(i));
      for (int sh = 0; sh <= 16; sh += 8)
        expect("komplementaer x2 channel", (got >> sh) & 255, (want >> sh) & 255, 0.03); // rounding and gamut
    }

    // Maurer rose: line count until closing, corners on the rose, corners hit exactly
    maurer(6, 71, 360);   // n even: period 360°, gcd(71,360)=1
    maurer(2, 39, 120);   // 360/gcd(39,360)
    maurer(5, 97, 180);   // n odd: period 180°
    maurer(4, 120, 3);    // just a triangle
    Maurer withRose = new Maurer(6, 71, 300, 1, true);
    expect("Rose: period", withRose.period(5000), 1, 1e-12);
    if (!(withRose.lineShare() < 1)) { fail++; System.out.println("FAILED: rose has no share"); }
    double[] rq = new double[2];
    withRose.penOnCanvas(withRose.lineShare() + (1 - withRose.lineShare()) * 0.25, rq);
    double rth = Math.atan2(rq[1], rq[0]);
    expect("Rose: point on the rose", Math.hypot(rq[0], rq[1]), Math.abs(300 * Math.sin(6 * rth)), 1e-6);
    Maurer back = new Maurer(6, 71, 300, -1, false), fwd = new Maurer(6, 71, 300, 1, false);
    double[] bq = new double[2], fq = new double[2];
    back.penOnCanvas(0.3, bq); fwd.penOnCanvas(0.7, fq);
    expect("backwards x", bq[0], fq[0], 1e-9);
    expect("backwards y", bq[1], fq[1], 1e-9);
    Maurer tb = new Maurer(6, 71, 300, 0.5, false);
    tb.canvasRpm = 0.25;
    expect("Maurer with turntable: period", tb.period(5000), 4, 1e-9);

    // Thomas attractor: period = length / speed, the diagonal x=y=z is preserved,
    // RK4 against finer steps, a view along the diagonal shows it as a point
    Thomas th = new Thomas(0.19, 0.1, 0, -0.1, 2000, 60, 100, 45, 35.26438968, 0, 0);
    expect("Thomas period", th.period(5000), 20, 1e-12);
    Thomas diag = new Thomas(0.19, 0.7, 0.7, 0.7, 50, 60, 1, Modes.THOMAS_AZ, Modes.THOMAS_EL, 0, 0);
    double[] p3 = new double[3];
    diag.point3(37.3, p3);
    expect("Thomas diagonal y", p3[1], p3[0], 1e-12);
    expect("Thomas diagonal z", p3[2], p3[0], 1e-12);
    double xs = 0.7; // dx/dτ = sin x - b x, with very small steps
    for (int i = 0; i < 373000; i++) xs += 1e-4 * (Math.sin(xs) - 0.19 * xs);
    expect("Thomas RK4", p3[0], xs, 1e-4);
    double[] q2 = new double[2];
    diag.penOnCanvas(37.3, q2);
    expect("Thomas view along the diagonal", Math.hypot(q2[0], q2[1]), 0, 1e-6); // the centre lies on the diagonal as well
    Thomas a1 = new Thomas(0.2, 1, 0, 0, 30, 60, 1, 10, 20, 30, 0), a2 = new Thomas(0.2, 1, 0, 0, 30, 60, 1, 10, 20, 30, 0);
    double[] r1 = new double[2], r2 = new double[2];
    a1.penOnCanvas(29.99, r1); a2.penOnCanvas(29.99, r2);
    expect("Thomas reproducible", r1[0], r2[0], 0);

    System.out.println(fail == 0 ? "Modes: all checks passed" : "Modes: " + fail + " failures");
    if (fail > 0) System.exit(1);
  }

  static void check(Spirograph s, boolean epi, double R, double r, double d, double turns) {
    expect((epi ? "Epi" : "Hypo") + " period", s.period(5000), turns, 1e-9);
    double[] q = new double[2];
    for (int i = 0; i <= 200; i++) {
      double t = i / 200.0 * turns;
      double th = 2 * Math.PI * t;
      double x, y;
      if (epi) {
        x = (R + r) * Math.cos(th) - d * Math.cos((R + r) / r * th);
        y = (R + r) * Math.sin(th) - d * Math.sin((R + r) / r * th);
      } else {
        x = (R - r) * Math.cos(th) + d * Math.cos((R - r) / r * th);
        y = (R - r) * Math.sin(th) - d * Math.sin((R - r) / r * th);
      }
      s.penOnCanvas(t, q);
      expect("Point x", q[0], x, 1e-9);
      expect("Point y", q[1], y, 1e-9);
    }
  }

  static void expect(String what, double got, double want, double tol) {
    if (Math.abs(got - want) > tol * Math.max(1, Math.abs(want))) {
      fail++;
      System.out.println("FAILED " + what + ": " + got + " instead of " + want);
    }
  }

  /** Maurer rose: line count, all corners on the rose and hit exactly by the PathTracer. */
  static void maurer(double n, double d, int steps) {
    Maurer m = new Maurer(n, d, 300, 1, false);
    expect("Maurer " + n + "/" + d + " lines", m.steps, steps, 0);
    for (int k = 0; k <= m.steps; k++) {
      double th = Math.toRadians(k * d), r = 300 * Math.sin(n * th);
      expect("Maurer corner x", m.vertexX(k), r * Math.cos(th), 1e-9);
      expect("Maurer corner y", m.vertexY(k), r * Math.sin(th), 1e-9);
    }
    expect("Maurer closed", Math.hypot(m.vertexX(m.steps) - m.vertexX(0), m.vertexY(m.steps) - m.vertexY(0)), 0, 1e-6);
    Analysis a = Analysis.of(m, 5000);
    expect("Maurer period", a.period, 1, 1e-12);
    PathTracer pt = new PathTracer(m, a.period, 1.0);
    java.util.HashSet<Long> hit = new java.util.HashSet<Long>();
    double len = 0;
    while (pt.next()) {
      len = pt.len;
      for (int k = 0; k <= m.steps; k++)
        if (Math.abs(pt.x - m.vertexX(k)) < 1e-6 && Math.abs(pt.y - m.vertexY(k)) < 1e-6) hit.add((long) k);
    }
    if (hit.size() < m.steps) { fail++; System.out.println("FAILED Maurer: only " + hit.size() + " corners hit"); }
    double lines = 0;
    for (int k = 1; k <= m.steps; k++) lines += Math.hypot(m.vertexX(k) - m.vertexX(k - 1), m.vertexY(k) - m.vertexY(k - 1));
    expect("Maurer length", len, lines, 1e-6);
  }
}
