package harmonograph.core;

/**
 * Spirograph: ein Zahnrad (r Zähne) rollt innen (Hypotrochoide) oder außen
 * (Epitrochoide) an einem festen Ring (R Zähne); der Stift sitzt im Abstand d
 * vom Radmittelpunkt. Längen in Zahn-Einheiten (Umfang = Zahl der Zähne mal
 * Teilung, der Maßstab fällt beim Zeichnen heraus).
 *
 * Mathematisch sind das zwei verkettete Kreise, daher erbt die Klasse von
 * {@link Epicycles}:
 *   hypo: (R-r) e^{i th} + d e^{-i (R-r)/r th}
 *   epi:  (R+r) e^{i th} - d e^{ i (R+r)/r th}
 * mit th = 2 pi * speedRpm * t (Umlauf des Radmittelpunkts um den Ring).
 * Die Kurve schließt sich nach r / ggT(R, r) Umläufen.
 */
public class Spirograph extends Epicycles {
  public final double ringTeeth, wheelTeeth, penDistance, speedRpm;
  public final boolean epi;

  public Spirograph(double ringTeeth, double wheelTeeth, double penDistance, boolean epi, double speedRpm) {
    this.ringTeeth = ringTeeth;
    this.wheelTeeth = Math.max(1e-6, wheelTeeth);
    this.penDistance = penDistance;
    this.epi = epi;
    this.speedRpm = speedRpm;
    double R = ringTeeth, r = this.wheelTeeth;
    if (epi) {
      set(new double[] { R + r, penDistance },
          new double[] { speedRpm, speedRpm * (R + r) / r },
          new double[] { 0, Math.PI });
    } else {
      set(new double[] { R - r, penDistance },
          new double[] { speedRpm, -speedRpm * (R - r) / r },
          new double[] { 0, 0 });
    }
  }

  /** Mittelpunkt des Rads aus der letzten Berechnung. */
  public double wheelX() { return lastJoints[2]; }
  public double wheelY() { return lastJoints[3]; }
}
