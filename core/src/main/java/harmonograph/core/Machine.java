package harmonograph.core;

/**
 * Mechanik der Zeichenmaschine (Konzept Abschnitt 3). Gemeinsamer Kern für
 * Desktop und Android: ohne JSON und ohne Processing, Werte als Felder.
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
public class Machine extends Generator {
  public double canvasRpm;
  public double offsetX, offsetY, handDistance;
  public double leftRpm, leftArm1, leftArm2, leftOffsetRad;
  public double rightRpm, rightArm1, rightArm2, rightExt;

  /** Zwischenergebnisse der letzten Berechnung (für die Maschinen-Einblendung). */
  public final double[] lastL = new double[2], lastR = new double[2];
  public final double[] lastPL = new double[2], lastPR = new double[2];
  public final double[] lastJ = new double[2], lastS = new double[2];
  public double lastCanvasAngle;

  /**
   * Stiftposition auf der Zeichenfläche (bereits um +phiC gedreht).
   * @return false, wenn die Stellung mechanisch unmöglich ist (kein Kreisschnitt)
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
  @Override
  public double maxAbsRpm() {
    double m = Math.max(Math.abs(leftRpm), Math.max(Math.abs(rightRpm), Math.abs(canvasRpm)));
    return m < 1e-9 ? 1 : m;
  }

  /**
   * Periode in Minuten: kgV der Einzelperioden 1/|n| (Drehzahlen rational genähert).
   * Gibt maxMinutes zurück, wenn keine kurze gemeinsame Periode existiert.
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
