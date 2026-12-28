package harmonograph.core;

/**
 * Builds the matching {@link Generator} from the machine section of the
 * parameter JSON. The core knows no JSON: desktop (Processing JSON) and
 * Android (org.json) pass the values in through {@link Reader}, so that both
 * use the same defaults and the same interpretation.
 *
 * Schema (machine):
 *   "mode": "harmonograph" (default, field may be missing) | "spirograph" | "epicycles" | "maurer" | "thomas"
 *   all modes: canvasRotationRpm (turntable, missing = 0)
 *   all except harmonograph also: table{ offsetX, offsetY } (mechanism next to the centre of rotation, missing = 0)
 *   harmonograph: canvasRotationRpm, base{...}, leftHand{...}, rightHand{...}
 *   spirograph:   spirograph{ ringTeeth, penDistance, wheels: [ { teeth, type: "hypo"|"epi", speedRpm }, ... ] }
 *                 (older format with one wheel: type, wheelTeeth, speedRpm directly in the section)
 *   epicycles:    epicycles{ circles: [ { radius, rpm, phaseDeg }, ... ] }
 *   thomas:       thomas{ b, start{ x, y, z }, skip (lead-in τ, not drawn), duration (time units τ), scale, speed (τ per minute),
 *                 azimuthDeg, elevationDeg, rollDeg, spinRpm }
 *   maurer:       maurer{ n, d (degrees per step), radius, speedRpm (passes per minute), showRose (true/false) }
 */
public final class Modes {
  private Modes() {}

  /** Access to values through paths relative to machine, e.g. "spirograph.ringTeeth" or "epicycles.circles.2.rpm". */
  public interface Reader {
    double num(String path, double def);
    String str(String path, String def);
    /** Length of the array at path, 0 if it is missing. */
    int size(String path);
    /** Boolean; numbers other than 0 count as true. */
    default boolean bool(String path, boolean def) { return num(path, def ? 1 : 0) != 0; }
  }

  // defaults of the newer modes (also used to fill in missing fields)
  public static final String SPIRO_TYPE = "hypo";
  public static final double SPIRO_RING = 105, SPIRO_WHEEL = 36, SPIRO_PEN = 30, SPIRO_RPM = 1;
  public static final double[][] EPI_CIRCLES = { { 200, 1, 0 }, { 70, -4, 0 }, { 30, 6, 90 } }; // radius, rpm, phaseDeg
  /** Only a guard against nonsensical files; in the UI the count is unlimited. */
  public static final int EPI_MAX_CIRCLES = 256;
  public static final int SPIRO_MAX_WHEELS = 64;
  public static final double THOMAS_B = 0.18, THOMAS_DURATION = 2000, THOMAS_SCALE = 60, THOMAS_SPEED = 100,
    THOMAS_AZ = 45, THOMAS_EL = 35.26438968, THOMAS_X0 = 0.1, THOMAS_Y0 = 0, THOMAS_Z0 = -0.1, THOMAS_SKIP = 50;
  public static final double MAURER_N = 6, MAURER_D = 71, MAURER_RADIUS = 300, MAURER_RPM = 1;

  public static String mode(Reader m) {
    String s = m.str("mode", Generator.HARMONOGRAPH);
    for (String k : Generator.MODES) if (k.equals(s)) return k;
    return Generator.HARMONOGRAPH;
  }

  public static Generator generator(Reader m) {
    String mode = mode(m);
    if (mode.equals(Generator.HARMONOGRAPH)) return machine(m);
    Generator g = mode.equals(Generator.SPIROGRAPH) ? spirograph(m)
      : mode.equals(Generator.MAURER) ? maurer(m) : mode.equals(Generator.THOMAS) ? thomas(m) : epicycles(m);
    g.canvasRpm = m.num("canvasRotationRpm", 0);
    g.tableOffsetX = m.num("table.offsetX", 0);
    g.tableOffsetY = m.num("table.offsetY", 0);
    return g;
  }

  public static Machine machine(Reader m) {
    Machine g = new Machine();
    g.canvasRpm = m.num("canvasRotationRpm", 0);
    g.offsetX = m.num("base.offsetX", 0);
    g.offsetY = m.num("base.offsetY", -500);
    g.handDistance = m.num("base.handDistance", 600);
    g.leftRpm = m.num("leftHand.speedRpm", 1);
    g.leftArm1 = m.num("leftHand.arm1Length", 100);
    g.leftArm2 = m.num("leftHand.arm2Length", 600);
    g.leftOffsetRad = Math.toRadians(m.num("leftHand.offsetAngleDeg", 0));
    g.rightRpm = m.num("rightHand.speedRpm", 1);
    g.rightArm1 = m.num("rightHand.arm1Length", 100);
    g.rightArm2 = m.num("rightHand.arm2Length", 600);
    g.rightExt = m.num("rightHand.arm2Extension", 0);
    return g;
  }

  /**
   * Spirograph: wheel chain from spirograph.wheels (teeth, type, speedRpm each).
   * Older files with just one wheel (type, wheelTeeth, speedRpm directly in the
   * section) are read as a chain with this one wheel.
   */
  public static Spirograph spirograph(Reader m) {
    double ring = m.num("spirograph.ringTeeth", SPIRO_RING), pen = m.num("spirograph.penDistance", SPIRO_PEN);
    int n = Math.min(SPIRO_MAX_WHEELS, m.size("spirograph.wheels"));
    if (n == 0) {
      return new Spirograph(ring, m.num("spirograph.wheelTeeth", SPIRO_WHEEL), pen,
        "epi".equals(m.str("spirograph.type", SPIRO_TYPE)), m.num("spirograph.speedRpm", SPIRO_RPM));
    }
    double[] teeth = new double[n], rpm = new double[n];
    boolean[] epi = new boolean[n];
    for (int k = 0; k < n; k++) {
      String p = "spirograph.wheels." + k + ".";
      teeth[k] = m.num(p + "teeth", SPIRO_WHEEL);
      epi[k] = "epi".equals(m.str(p + "type", SPIRO_TYPE));
      rpm[k] = m.num(p + "speedRpm", SPIRO_RPM);
    }
    return new Spirograph(ring, pen, teeth, epi, rpm);
  }

  public static Epicycles epicycles(Reader m) {
    int n = Math.min(EPI_MAX_CIRCLES, m.size("epicycles.circles"));
    double[] r = new double[n], f = new double[n], ph = new double[n];
    for (int k = 0; k < n; k++) {
      String p = "epicycles.circles." + k + ".";
      r[k] = m.num(p + "radius", 0);
      f[k] = m.num(p + "rpm", 0);
      ph[k] = Math.toRadians(m.num(p + "phaseDeg", 0));
    }
    return new Epicycles(r, f, ph);
  }

  public static Maurer maurer(Reader m) {
    return new Maurer(m.num("maurer.n", MAURER_N), m.num("maurer.d", MAURER_D), m.num("maurer.radius", MAURER_RADIUS),
      m.num("maurer.speedRpm", MAURER_RPM), m.bool("maurer.showRose", false));
  }

  public static Thomas thomas(Reader m) {
    return new Thomas(m.num("thomas.b", THOMAS_B),
      m.num("thomas.start.x", THOMAS_X0), m.num("thomas.start.y", THOMAS_Y0), m.num("thomas.start.z", THOMAS_Z0),
      m.num("thomas.skip", THOMAS_SKIP),
      m.num("thomas.duration", THOMAS_DURATION), m.num("thomas.scale", THOMAS_SCALE), m.num("thomas.speed", THOMAS_SPEED),
      m.num("thomas.azimuthDeg", THOMAS_AZ), m.num("thomas.elevationDeg", THOMAS_EL),
      m.num("thomas.rollDeg", 0), m.num("thomas.spinRpm", 0));
  }
}
