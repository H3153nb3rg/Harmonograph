package harmonograph.core;

/**
 * Baut den passenden {@link Generator} aus dem machine-Abschnitt des
 * Parameter-JSON. Der Kern kennt kein JSON: Desktop (Processing-JSON) und
 * Android (org.json) reichen die Werte über {@link Reader} herein, damit beide
 * dieselben Standardwerte und dieselbe Auslegung benutzen.
 *
 * Schema (machine):
 *   "mode": "harmonograph" (Standard, Feld darf fehlen) | "spirograph" | "epicycles" | "maurer" | "thomas"
 *   alle Modi: canvasRotationRpm (Drehtisch, fehlt = 0)
 *   alle außer harmonograph zusätzlich: table{ offsetX, offsetY } (Mechanik neben der Drehmitte, fehlt = 0)
 *   harmonograph: canvasRotationRpm, base{...}, leftHand{...}, rightHand{...}
 *   spirograph:   spirograph{ ringTeeth, penDistance, wheels: [ { teeth, type: "hypo"|"epi", speedRpm }, ... ] }
 *                 (älteres Format mit einem Rad: type, wheelTeeth, speedRpm direkt im Abschnitt)
 *   epicycles:    epicycles{ circles: [ { radius, rpm, phaseDeg }, ... ] }
 *   thomas:       thomas{ b, start{ x, y, z }, skip (Vorlauf τ, ungezeichnet), duration (Zeiteinheiten τ), scale, speed (τ pro Minute),
 *                 azimuthDeg, elevationDeg, rollDeg, spinRpm }
 *   maurer:       maurer{ n, d (Grad je Schritt), radius, speedRpm (Durchläufe pro Minute), showRose (true/false) }
 */
public final class Modes {
  private Modes() {}

  /** Zugriff auf Werte über Pfade relativ zu machine, z. B. "spirograph.ringTeeth" oder "epicycles.circles.2.rpm". */
  public interface Reader {
    double num(String path, double def);
    String str(String path, String def);
    /** Länge des Arrays unter path, 0 wenn es fehlt. */
    int size(String path);
    /** Wahrheitswert; Zahlen ungleich 0 gelten als wahr. */
    default boolean bool(String path, boolean def) { return num(path, def ? 1 : 0) != 0; }
  }

  // Standardwerte neuer Modi (auch für die Ergänzung fehlender Felder)
  public static final String SPIRO_TYPE = "hypo";
  public static final double SPIRO_RING = 105, SPIRO_WHEEL = 36, SPIRO_PEN = 30, SPIRO_RPM = 1;
  public static final double[][] EPI_CIRCLES = { { 200, 1, 0 }, { 70, -4, 0 }, { 30, 6, 90 } }; // radius, rpm, phaseDeg
  /** Nur Schutz vor unsinnigen Dateien; in der Oberfläche ist die Anzahl frei. */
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
   * Spirograph: Räderkette aus spirograph.wheels (je teeth, type, speedRpm).
   * Ältere Dateien mit nur einem Rad (type, wheelTeeth, speedRpm direkt im
   * Abschnitt) werden wie eine Kette mit diesem einen Rad gelesen.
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
