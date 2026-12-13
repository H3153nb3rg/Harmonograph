package harmonograph.core;

/**
 * Spirograph mit einer Kette von Zahnrädern: Rad 1 rollt innen (Hypotrochoide)
 * oder außen (Epitrochoide) an einem festen Ring mit R Zähnen, Rad 2 rollt
 * ebenso an Rad 1, und so weiter. Der Stift sitzt im Abstand d vom
 * Mittelpunkt des letzten Rads. Längen in Zahn-Einheiten.
 *
 * Jede Stufe k braucht einen eigenen Antrieb: ihr Mittelpunkt umläuft den
 * Mittelpunkt des vorigen Rads mit speed_k Umdrehungen pro Minute, gemessen
 * im mitdrehenden System des vorigen Rads. Abrollen ohne Rutschen ergibt dann
 * die Eigendrehung (rho = Radius des vorigen Rads bzw. des Rings):
 *   innen:  psi_k = -(rho - r_k) / r_k * theta_k,  Mittelpunktsabstand rho - r_k
 *   außen:  psi_k = +(rho + r_k) / r_k * theta_k,  Mittelpunktsabstand rho + r_k
 * Absolute Winkel: alpha_k = Phi_{k-1} + theta_k (Lage des Mittelpunkts),
 * Phi_k = Phi_{k-1} + psi_k (Drehung des Rads). Alle Winkel sind linear in t,
 * die Kurve ist also eine Summe von n+1 Zeigern: daher erbt die Klasse von
 * {@link Epicycles}. Mit einem Rad entsteht die klassische Hypo- bzw.
 * Epitrochoide:
 *   hypo: (R-r) e^{i th} + d e^{-i (R-r)/r th}
 *   epi:  (R+r) e^{i th} - d e^{ i (R+r)/r th}
 * (Stift beim äußeren letzten Rad um 180° versetzt, wie in der Formel üblich.)
 */
public class Spirograph extends Epicycles {
  public final double ringTeeth, penDistance;
  /** Zähne, Lage (true = außen) und Antrieb je Rad, Rad 1 zuerst. */
  public final double[] wheelTeeth, wheelRpm;
  public final boolean[] wheelEpi;

  /** Klassischer Spirograph mit einem Rad. */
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
    double rho = ringTeeth, spin = 0; // Radius und Drehzahl der Stufe davor (Ring steht)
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

  /** Mittelpunkt von Rad k (0-basiert) aus der letzten Berechnung, vor dem Drehtisch. */
  public double wheelX(int k) { return lastJoints[2 * k + 2]; }
  public double wheelY(int k) { return lastJoints[2 * k + 3]; }
  /** Mittelpunkt des letzten Rads. */
  public double wheelX() { return wheelX(wheels() - 1); }
  public double wheelY() { return wheelY(wheels() - 1); }
}
