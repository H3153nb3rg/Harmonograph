package harmonograph.core;

/**
 * Prüft Spirograph und Epizykel gegen die geschlossenen Formeln der
 * Hypo- und Epitrochoide sowie die berechnete Periode.
 * Aufruf: ModesTest (Exit-Code 1 bei Fehler)
 */
public class ModesTest {
  static int fail = 0;

  public static void main(String[] args) {
    double[] q = new double[2];
    // Hypotrochoide R=105, r=36, d=30: schließt sich nach 36/ggT(105,36)=12 Umläufen
    check(new Spirograph(105, 36, 30, false, 1), false, 105, 36, 30, 12);
    // Epitrochoide R=96, r=40, d=55: 40/ggT(96,40)=5 Umläufe
    check(new Spirograph(96, 40, 55, true, 1), true, 96, 40, 55, 5);
    // langsamer Antrieb streckt nur die Zeit
    Spirograph slow = new Spirograph(96, 40, 55, true, 0.5);
    expect("Periode bei 0.5 RPM", slow.period(5000), 10, 1e-9);

    // Epizykel mit Frequenzen 1, -4, 6 (alle = 1 mod 5): Periode 1, 5-zählige Symmetrie
    Epicycles e = new Epicycles(new double[] { 200, 60, 25 }, new double[] { 1, -4, 6 }, new double[] { 0, 0.3, 1.1 });
    expect("Epizykel Periode", e.period(5000), 1, 1e-12);
    double[] p0 = new double[2], p1 = new double[2];
    for (int i = 0; i < 50; i++) {
      double t = i / 50.0 * e.period(5000);
      e.penOnCanvas(t, p0);
      e.penOnCanvas(t + 0.2, p1); // 1/5 Periode später = Drehung um 72°
      double a = 2 * Math.PI / 5, c = Math.cos(a), s = Math.sin(a);
      expect("Symmetrie x", p1[0], p0[0] * c - p0[1] * s, 1e-9);
      expect("Symmetrie y", p1[1], p0[0] * s + p0[1] * c, 1e-9);
    }
    // Kreis mit Radius 0 zählt nicht für Periode und Schrittweite
    Epicycles z = new Epicycles(new double[] { 100, 0 }, new double[] { 2, 0.123456789 }, new double[] { 0, 0 });
    expect("Radius 0 ignoriert", z.period(5000), 0.5, 1e-12);
    // Analyse läuft durch und findet den erwarteten Radius
    Analysis an = Analysis.of(new Spirograph(105, 36, 30, false, 1), 5000);
    expect("maxRadius Hypo", an.maxRadius, 105 - 36 + 30, 1e-3);
    if (an.gaps != 0) { fail++; System.out.println("FEHLER: Lücken im Spirograph"); }

    // Drehtisch: Kreis mit +1 RPM auf einem Tisch mit -1 RPM steht auf dem Papier still
    Epicycles still = new Epicycles(new double[] { 120 }, new double[] { 1 }, new double[] { 0 });
    still.canvasRpm = -1;
    for (int i = 0; i < 20; i++) {
      still.penOnCanvas(i * 0.037, q);
      expect("Drehtisch steht x", q[0], 120, 1e-9);
      expect("Drehtisch steht y", q[1], 0, 1e-9);
    }
    // Versatz ohne eigene Bewegung: Stift zeichnet einen Kreis mit Radius |Versatz|
    Epicycles off = new Epicycles(new double[] { 0 }, new double[] { 0 }, new double[] { 0 });
    off.canvasRpm = 0.5; off.tableOffsetX = 60; off.tableOffsetY = 80;
    expect("Versatz Periode", off.period(5000), 2, 1e-12);
    for (int i = 0; i < 20; i++) {
      off.penOnCanvas(i * 0.11, q);
      expect("Versatz Radius", Math.hypot(q[0], q[1]), 100, 1e-9);
    }
    // Drehtisch verlängert die Periode: Hypo 105/36 (12 min) mit Tisch 1/5 RPM -> kgV(12, 5) = 60
    Spirograph rot = new Spirograph(105, 36, 30, false, 1);
    rot.canvasRpm = 0.2;
    expect("Periode mit Drehtisch", rot.period(5000), 60, 1e-9);

    System.out.println(fail == 0 ? "Modi: alle Prüfungen bestanden" : "Modi: " + fail + " Fehler");
    if (fail > 0) System.exit(1);
  }

  static void check(Spirograph s, boolean epi, double R, double r, double d, double turns) {
    expect((epi ? "Epi" : "Hypo") + " Periode", s.period(5000), turns, 1e-9);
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
      expect("Punkt x", q[0], x, 1e-9);
      expect("Punkt y", q[1], y, 1e-9);
    }
  }

  static void expect(String what, double got, double want, double tol) {
    if (Math.abs(got - want) > tol * Math.max(1, Math.abs(want))) {
      fail++;
      System.out.println("FEHLER " + what + ": " + got + " statt " + want);
    }
  }
}
