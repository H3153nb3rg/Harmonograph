import processing.data.JSONObject;

/**
 * Mechanik der Zeichenmaschine (Konzept Abschnitt 3).
 *
 * Koordinaten: Einheiten wie htmlspirograph.com, Ursprung = Drehmitte der
 * Zeichenfläche, y zeigt wie im Original nach UNTEN (Bildschirmkoordinaten).
 * Zeit t in Minuten, Winkel in Radiant.
 *
 * Am Quelltext von htmlspirograph.com geprüft (calc() in der Seite): Das
 * Original erhöht pro Schritt jeden Winkel um "rota" Grad. Mit speedRpm = rota
 * und t = Schritte/360 ergibt penOnCanvas() dieselben Punkte (Abweichung
 * unter 1e-4 Einheiten über 3000 Schritte für alle 100 Galerie-Presets).
 */
public class Machine {
  public double canvasRpm;
  public double offsetX, offsetY, handDistance;
  public double leftRpm, leftArm1, leftArm2, leftOffsetRad;
  public double rightRpm, rightArm1, rightArm2, rightExt;

  /** Zwischenergebnisse der letzten Berechnung (für die Maschinen-Einblendung). */
  public final double[] lastL = new double[2], lastR = new double[2];
  public final double[] lastPL = new double[2], lastPR = new double[2];
  public final double[] lastJ = new double[2], lastS = new double[2];
  public double lastCanvasAngle;

  public static Machine fromJSON(JSONObject machine) {
    Machine m = new Machine();
    m.canvasRpm = machine.getDouble("canvasRotationRpm", 0);
    JSONObject b = machine.getJSONObject("base");
    m.offsetX = b.getDouble("offsetX", 0);
    m.offsetY = b.getDouble("offsetY", -500);
    m.handDistance = b.getDouble("handDistance", 600);
    JSONObject l = machine.getJSONObject("leftHand");
    m.leftRpm = l.getDouble("speedRpm", 1);
    m.leftArm1 = l.getDouble("arm1Length", 100);
    m.leftArm2 = l.getDouble("arm2Length", 600);
    m.leftOffsetRad = Math.toRadians(l.getDouble("offsetAngleDeg", 0));
    JSONObject r = machine.getJSONObject("rightHand");
    m.rightRpm = r.getDouble("speedRpm", 1);
    m.rightArm1 = r.getDouble("arm1Length", 100);
    m.rightArm2 = r.getDouble("arm2Length", 600);
    m.rightExt = r.getDouble("arm2Extension", 0);
    return m;
  }

  /**
   * Stiftposition auf der Zeichenfläche (bereits um +phiC gedreht).
   * @return false, wenn die Stellung mechanisch unmöglich ist (kein Kreisschnitt)
   */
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

    // Schnitt der Kreise (PL, a2L) und (PR, a2R)
    double dx = prx - plx, dy = pry - ply;
    double d2 = dx * dx + dy * dy;
    double d = Math.sqrt(d2);
    if (d < 1e-12 || d > leftArm2 + rightArm2 || d < Math.abs(leftArm2 - rightArm2)) return false;
    double a = (leftArm2 * leftArm2 - rightArm2 * rightArm2 + d2) / (2 * d);
    double h2 = leftArm2 * leftArm2 - a * a;
    double h = h2 > 0 ? Math.sqrt(h2) : 0;
    double mx = plx + a * dx / d, my = ply + a * dy / d;
    // immer dieselbe Lösung wie im Original: links vom Vektor PL->PR (y nach unten)
    double jx = mx - h * dy / d, jy = my + h * dx / d;
    lastJ[0] = jx; lastJ[1] = jy;

    // Stift: Verlängerung von Arm 2 rechts über das Gelenk hinaus
    double ex = jx - prx, ey = jy - pry;
    double el = Math.sqrt(ex * ex + ey * ey);
    double sx = jx + rightExt * ex / el, sy = jy + rightExt * ey / el;
    lastS[0] = sx; lastS[1] = sy;

    // Zeichenfläche dreht mit phiC; wie im Original (na + Crot) wird der
    // Stiftpunkt um +phiC in die Koordinaten der Zeichenfläche gedreht.
    double phiC = TWO_PI * canvasRpm * t;
    lastCanvasAngle = phiC;
    double c = Math.cos(phiC), s = Math.sin(phiC);
    out[0] = sx * c - sy * s;
    out[1] = sx * s + sy * c;
    return true;
  }

  /** Größter Betrag der Drehzahlen (für die Schrittweite). */
  public double maxAbsRpm() {
    double m = Math.max(Math.abs(leftRpm), Math.max(Math.abs(rightRpm), Math.abs(canvasRpm)));
    return m < 1e-9 ? 1 : m;
  }

  /**
   * Periode in Minuten: kgV der Einzelperioden 1/|n| (Drehzahlen rational genähert).
   * Gibt maxMinutes zurück, wenn keine kurze gemeinsame Periode existiert.
   */
  public double period(double maxMinutes) {
    double[] rpms = { leftRpm, rightRpm, canvasRpm };
    long num = 0, den = 0; // Periode = num/den
    for (double n : rpms) {
      if (Math.abs(n) < 1e-9) continue;
      long[] pq = rational(Math.abs(n), 1e-6, 100000);
      if (pq == null) return maxMinutes;
      // Periode von n = p/q ist q/p
      long pn = pq[1], pd = pq[0];
      if (num == 0) { num = pn; den = pd; }
      else {
        num = lcm(num, pn);
        den = gcd(den, pd);
        if (num <= 0 || num > 1_000_000_000L) return maxMinutes;
      }
    }
    if (num == 0) return 1; // alles steht still
    double T = (double) num / den;
    return Math.min(T, maxMinutes);
  }

  static long gcd(long a, long b) { while (b != 0) { long t = a % b; a = b; b = t; } return Math.abs(a); }
  static long lcm(long a, long b) { return a / gcd(a, b) * b; }

  /** Kettenbruch-Näherung x ≈ p/q mit relativer Toleranz. */
  static long[] rational(double x, double tol, long maxDen) {
    long p0 = 0, q0 = 1, p1 = 1, q1 = 0;
    double v = x;
    for (int i = 0; i < 64; i++) {
      long a = (long) Math.floor(v);
      long p2 = a * p1 + p0, q2 = a * q1 + q0;
      if (q2 > maxDen) break;
      p0 = p1; q0 = q1; p1 = p2; q1 = q2;
      if (Math.abs(x - (double) p1 / q1) <= tol * Math.max(1, x)) return new long[] { p1, q1 };
      double frac = v - a;
      if (frac < 1e-12) break;
      v = 1 / frac;
    }
    if (q1 != 0 && Math.abs(x - (double) p1 / q1) <= tol * Math.max(1, x)) return new long[] { p1, q1 };
    return null;
  }
}
