import java.util.*;
import harmonograph.core.*;
import processing.data.JSONArray;
import processing.data.JSONObject;

/**
 * Zufallsgeneratoren für die Maschine; Stift, Palette, Export und Video
 * bleiben unverändert.
 *
 * Harmonograph: portiert aus htmlspirograph.com (randomizer(3), Knopf "D"),
 * Werte und Wahrscheinlichkeiten wie im Original.
 * Spirograph und Epizykel: eigene Regeln, siehe spirograph() und epicycles().
 */
public class Randomizer {
  /** Zufallsmaschine für den aktiven Modus. */
  public static Params random(Params base, Random rnd) {
    String mode = base.mode();
    if (mode.equals(Generator.SPIROGRAPH)) return spirograph(base, rnd);
    if (mode.equals(Generator.EPICYCLES)) return epicycles(base, rnd);
    return variantD(base, rnd);
  }

  /** Ringgrößen handelsüblicher Spirograph-Sets (Zähne). */
  static final int[] RINGS = { 96, 105, 120, 144, 150 };

  /**
   * Spirograph: Ring aus einem üblichen Set, Rad mit 15 bis 90 Zähnen, das sich
   * erst nach mindestens 3 Umläufen schließt (sonst wird das Bild zu schlicht),
   * Stift zwischen 30 % und 130 % des Radradius; außen rollend mit 35 %.
   */
  public static Params spirograph(Params base, Random rnd) {
    Params p = base.copy();
    int R = RINGS[rnd.nextInt(RINGS.length)];
    boolean epi = rnd.nextDouble() < 0.35;
    int maxR = epi ? 90 : Math.min(90, R - 8);
    int r;
    do r = 15 + rnd.nextInt(maxR - 15 + 1); while (r / gcd(R, r) < 3 || r == R);
    double d = Math.round(r * (0.3 + rnd.nextDouble()));
    JSONObject s = Params.obj(p.machine(), "spirograph");
    s.setString("type", epi ? "epi" : "hypo");
    s.setInt("ringTeeth", R);
    s.setInt("wheelTeeth", r);
    s.setDouble("penDistance", d);
    if (!s.hasKey("speedRpm")) s.setInt("speedRpm", 1);
    randomTable(p, rnd, epi ? R + r + d : R - r + d);
    return finish(p, "spirograph");
  }

  /**
   * Epizykel: 2 bis 5 Kreise. Erster Kreis dreht mit 1 RPM, alle anderen mit
   * 1 + s·j (j = -4..4, ohne 0, paarweise verschieden), daher s-zählige
   * Symmetrie (s = 2..9). Radien schrumpfen je Kreis auf 25 % bis 70 %.
   * Gleitkomma-Rundung (z. B. 6.02) ist unkritisch, die Periode wird rational genähert.
   */
  public static Params epicycles(Params base, Random rnd) {
    Params p = base.copy();
    int n = 2 + rnd.nextInt(4);
    int sym = 2 + rnd.nextInt(8);
    Set<Integer> used = new HashSet<Integer>();
    used.add(1);
    JSONArray c = new JSONArray();
    double radius = 200;
    c.append(Params.circle(radius, 1, 0));
    for (int k = 1; k < n; k++) {
      int f;
      do {
        int j = rnd.nextInt(9) - 4;
        f = 1 + sym * j;
      } while (f == 1 || used.contains(f));
      used.add(f);
      radius = Math.max(1, Math.round(radius * (0.25 + rnd.nextDouble() * 0.45)));
      c.append(Params.circle(radius, f, Math.floor(rnd.nextDouble() * 360)));
    }
    // Mit 50 % einen Kreis leicht verstimmen: die Figur dreht sich dann langsam
    // und füllt sich zu einer dichten Rosette (Periode 50 bis 100 Minuten).
    if (rnd.nextDouble() < 0.5) {
      JSONObject k = c.getJSONObject(1 + rnd.nextInt(n - 1));
      double f = k.getDouble("rpm");
      k.setDouble("rpm", f + (rnd.nextDouble() < 0.5 ? -1 : 1) * (rnd.nextDouble() < 0.5 ? 0.01 : 0.02));
    }
    Params.obj(p.machine(), "epicycles").setJSONArray("circles", c);
    double reach = 0;
    for (int i = 0; i < c.size(); i++) reach += Math.abs(c.getJSONObject(i).getDouble("radius"));
    randomTable(p, rnd, reach);
    return finish(p, "epizykel");
  }

  /**
   * Drehtisch für Spirograph und Epizykel: mit 40 % dreht der Tisch mit ±1/n RPM
   * (n = 2..12, die Periode bleibt endlich), mit 30 % steht die Mechanik dazu
   * bis zu 40 % ihrer Reichweite neben der Drehmitte. Sonst steht der Tisch still.
   */
  static void randomTable(Params p, Random rnd, double reach) {
    JSONObject m = p.machine();
    m.remove("canvasRotationRpm");
    m.remove("table");
    if (rnd.nextDouble() >= 0.4) return;
    m.setDouble("canvasRotationRpm", sign(rnd) / (2 + rnd.nextInt(11)));
    if (rnd.nextDouble() < 0.3 / 0.4) {
      double r = rnd.nextDouble() * 0.4 * reach, a = rnd.nextDouble() * 2 * Math.PI;
      JSONObject t = Params.obj(m, "table");
      t.setDouble("offsetX", Math.round(r * Math.cos(a)));
      t.setDouble("offsetY", Math.round(r * Math.sin(a)));
    }
  }

  static Params finish(Params p, String generator) {
    p.json.remove("source");
    p.json.remove("unmapped");
    JSONObject src = new JSONObject();
    src.setString("generator", "randomizer-" + generator);
    p.json.setJSONObject("source", src);
    p.setName("zufall");
    return p;
  }

  static int gcd(int a, int b) { while (b != 0) { int t = a % b; a = b; b = t; } return Math.abs(a); }

  static final double TOLERANCE = 20;      // lokale Toleranz in randomizer()
  static final double ARM_TOLERANCE = 2;   // globale Toleranz in fixrightarm2()

  public static Params variantD(Params base, Random rnd) {
    Params p = base.copy();
    double Cr, Lr, Rr, rm, crota, lrota, rrota;

    rm = rnd.nextDouble() * 5;
    Cr = Math.max(1, Math.ceil(rnd.nextDouble() * 10));
    double crmmax = Math.floor(50 / Cr);
    double crm = crmmax + 1 - Math.ceil(Math.sqrt(rnd.nextDouble() * (crmmax * crmmax)));
    double add = 0;
    if (crm < 4) add = 1 / Math.max(1, Math.ceil(rnd.nextDouble() * (4 - crm) * 2));
    Lr = Cr * (crm + add);
    Rr = 1 / (Math.max(1, Math.ceil(rnd.nextDouble() * 32)) * (rm == 1 ? 10 : 1));

    crota = Cr / 10 * sign(rnd);
    lrota = Lr / 10 * sign(rnd);
    rrota = Rr / 10 * sign(rnd);
    if (rnd.nextDouble() < 0.3) { double t = crota; crota = lrota; lrota = t; }

    double handlrot = Math.floor(rnd.nextDouble() * 360);
    double hbx = Math.round(rnd.nextDouble() * 200 - 100);
    double hby = Math.round(rnd.nextDouble() * 350 - 500);
    double larm1 = Math.round(Math.sqrt(rnd.nextDouble()) * 150);
    double rarm1 = Math.round(Math.sqrt(rnd.nextDouble()) * 150);

    double mind = larm1 + rarm1 + 50 + TOLERANCE, corr = 100 - hby;
    if (corr < mind) corr = mind;
    double hdist = Math.round(Math.sqrt(rnd.nextDouble()) * (corr - mind) + mind);
    double minl = (larm1 + rarm1 + hdist + TOLERANCE) / 2;
    double maxd = hdist - (larm1 + rarm1) - TOLERANCE;
    double arm = Math.round(minl + rnd.nextDouble() * 100);
    double d = Math.round(rnd.nextDouble() * maxd);
    double larm2 = arm;
    double rarm2 = fixRightArm2(arm + d, hdist, larm1, rarm1, larm2);

    if (larm2 > larm1 && rnd.nextDouble() < 0.5) { double t = rrota; rrota = lrota; lrota = t; }
    double ext = Math.round(rnd.nextDouble() * 100);

    JSONObject m = p.machine();
    m.setDouble("canvasRotationRpm", crota);
    JSONObject b = m.getJSONObject("base");
    b.setDouble("offsetX", hbx); b.setDouble("offsetY", hby); b.setDouble("handDistance", hdist);
    JSONObject l = m.getJSONObject("leftHand");
    l.setDouble("speedRpm", lrota); l.setDouble("arm1Length", larm1); l.setDouble("arm2Length", larm2);
    l.setDouble("offsetAngleDeg", handlrot);
    JSONObject r = m.getJSONObject("rightHand");
    r.setDouble("speedRpm", rrota); r.setDouble("arm1Length", rarm1); r.setDouble("arm2Length", rarm2);
    r.setDouble("arm2Extension", ext);

    p.json.remove("source");
    p.json.remove("unmapped");
    JSONObject src = new JSONObject();
    src.setString("generator", "randomizer-D");
    p.json.setJSONObject("source", src);
    p.setName("zufall");
    return p;
  }

  static double sign(Random rnd) { return rnd.nextDouble() < 0.5 ? -1 : 1; }

  /** fixrightarm2() des Originals: rechten Arm 2 auf einen baubaren Bereich begrenzen. */
  static double fixRightArm2(double d, double hdist, double larm1, double rarm1, double larm2) {
    double maxd = hdist - (larm1 + rarm1) + larm2 - ARM_TOLERANCE;
    double mind = larm2 - (hdist - (larm1 + rarm1)) + ARM_TOLERANCE;
    double mind2 = (hdist + larm1 + rarm1) - larm2 + ARM_TOLERANCE;
    if (mind2 > mind) mind = mind2;
    if (d > maxd) d = maxd;
    if (d < mind) d = mind;
    return d;
  }
}
