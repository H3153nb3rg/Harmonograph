package harmonograph.core;

/**
 * Epizykel (Fourier-Kreise): N verkettete Zeiger, Kreis k hat den Radius r_k,
 * dreht mit f_k Umdrehungen pro Minute und startet beim Winkel phi_k.
 *
 *   Stift(t) = Summe_k r_k * (cos(2 pi f_k t + phi_k), sin(2 pi f_k t + phi_k))
 *
 * Die Kurve ist geschlossen, wenn alle Frequenzverhältnisse rational sind;
 * sind alle f_k = 1 (mod s), hat das Bild s-zählige Drehsymmetrie.
 * Der Spirograph ist der Sonderfall mit zwei Kreisen ({@link Spirograph}).
 */
public class Epicycles extends Generator {
  public double[] radius = new double[0], rpm = new double[0], phaseRad = new double[0];

  /** Gelenke der letzten Berechnung in Koordinaten der Mechanik (vor Drehtisch): Mittelpunkt, Ende von Kreis 1, ..., Stift (je x,y). */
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
    toCanvas(x, y, t, out); // Drehtisch (ohne Drehung und Versatz: unverändert)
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
