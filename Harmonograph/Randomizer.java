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
 * Spirograph, Epizykel, Maurer-Rose und Thomas-Attraktor: eigene Regeln,
 * siehe spirograph(), epicycles(), maurer() und thomas().
 */
public class Randomizer {
  /** Zufallsmaschine für den aktiven Modus. */
  public static Params random(Params base, Random rnd) {
    String mode = base.mode();
    if (mode.equals(Generator.SPIROGRAPH)) return spirograph(base, rnd);
    if (mode.equals(Generator.EPICYCLES)) return epicycles(base, rnd);
    if (mode.equals(Generator.MAURER)) return maurer(base, rnd);
    if (mode.equals(Generator.THOMAS)) return thomas(base, rnd);
    return variantD(base, rnd);
  }

  /** Ringgrößen handelsüblicher Spirograph-Sets (Zähne). */
  static final int[] RINGS = { 96, 105, 120, 144, 150 };

  /**
   * Spirograph: Ring aus einem üblichen Set, 1 bis 3 Räder. Rad 1 hat 15 bis 90
   * Zähne und schließt sich erst nach mindestens 3 Umläufen (sonst wird das Bild
   * zu schlicht), außen rollend mit 35 %. Weitere Räder sind kleiner als ihr
   * Vorgänger (innen) oder beliebig (außen, 30 %) und laufen mit ±1..3 RPM um.
   * Stift zwischen 30 % und 130 % des letzten Radradius.
   */
  public static Params spirograph(Params base, Random rnd) {
    Params p = base.copy();
    int R = RINGS[rnd.nextInt(RINGS.length)];
    // 1 Rad (55 %), 2 Räder (35 %) oder 3 Räder (10 %)
    double u = rnd.nextDouble();
    int n = u < 0.55 ? 1 : u < 0.9 ? 2 : 3;
    JSONArray wl = new JSONArray();
    int parent = R;
    double reach = 0;
    for (int k = 0; k < n; k++) {
      boolean epi = rnd.nextDouble() < (k == 0 ? 0.35 : 0.3);
      int lo = k == 0 ? 15 : 6, hi = epi ? (k == 0 ? 90 : Math.max(lo, parent)) : Math.min(k == 0 ? 90 : parent - 3, parent - 3);
      if (hi < lo) { epi = true; hi = Math.max(lo, parent); }
      int r, tries = 0;
      do r = lo + rnd.nextInt(hi - lo + 1); while ((r / gcd(parent, r) < 3 || r == parent) && ++tries < 50);
      // weitere Stufen drehen mit kleinen ganzen Verhältnissen, damit sich die Figur schließt
      double speed = k == 0 ? 1 : (rnd.nextDouble() < 0.5 ? -1 : 1) * (1 + rnd.nextInt(3));
      wl.append(Params.wheel(r, epi, speed));
      reach += epi ? parent + r : parent - r;
      parent = r;
    }
    double d = Math.round(parent * (0.3 + rnd.nextDouble()));
    JSONObject s = new JSONObject();
    s.setInt("ringTeeth", R);
    s.setDouble("penDistance", d);
    s.setJSONArray("wheels", wl);
    p.machine().setJSONObject("spirograph", s);
    randomTable(p, rnd, reach + d);
    return finish(p, "spirograph");
  }

  /**
   * Epizykel: 2 bis 6 Kreise. Erster Kreis dreht mit 1 RPM, alle anderen mit
   * 1 + s·j (j = -4..4, ohne 0, paarweise verschieden), daher s-zählige
   * Symmetrie (s = 2..9). Radien schrumpfen je Kreis auf 25 % bis 70 %.
   * Gleitkomma-Rundung (z. B. 6.02) ist unkritisch, die Periode wird rational genähert.
   */
  public static Params epicycles(Params base, Random rnd) {
    Params p = base.copy();
    int n = 2 + rnd.nextInt(5);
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
   * Maurer-Rose: n = 2..9, Winkelschritt d = 2..179° so gewählt, dass die Figur
   * mindestens 60 Linien hat (sonst bleibt sie ein schlichtes Vieleck) und d
   * Mit 30 % wird die Rose mitgezeichnet, der Drehtisch wie bei den anderen Modi.
   */
  public static Params maurer(Params base, Random rnd) {
    Params p = base.copy();
    int n, d, tries = 0;
    do {
      n = 2 + rnd.nextInt(8);
      d = 2 + rnd.nextInt(178);
    } while (new Maurer(n, d, 300, 1, false).steps < 60 && ++tries < 100);
    JSONObject r = new JSONObject();
    r.setInt("n", n);
    r.setInt("d", d);
    r.setDouble("radius", Modes.MAURER_RADIUS);
    r.setDouble("speedRpm", Modes.MAURER_RPM);
    r.setBoolean("showRose", rnd.nextDouble() < 0.3);
    p.machine().setJSONObject("maurer", r);
    randomTable(p, rnd, Modes.MAURER_RADIUS);
    return finish(p, "maurer");
  }

  /**
   * Thomas-Attraktor: b im chaotischen Bereich 0,10 bis 0,21, Länge 1000 bis
   * 4000, zufälliger Startpunkt nahe dem Ursprung. Mit 40 % der Blick entlang
   * der Raumdiagonale (dreizählige Symmetrie), sonst ein beliebiger Blick.
   * Mit 15 % dreht sich der Blick langsam beim Zeichnen.
   */
  public static Params thomas(Params base, Random rnd) {
    Params p = base.copy();
    JSONObject r = new JSONObject();
    r.setDouble("b", Math.round((0.10 + rnd.nextDouble() * 0.11) * 1000) / 1000.0);
    JSONObject st = new JSONObject();
    st.setDouble("x", Math.round((rnd.nextDouble() - 0.5) * 200) / 100.0);
    st.setDouble("y", Math.round((rnd.nextDouble() - 0.5) * 200) / 100.0);
    st.setDouble("z", Math.round((rnd.nextDouble() - 0.5) * 200) / 100.0);
    r.setJSONObject("start", st);
    r.setDouble("skip", Modes.THOMAS_SKIP);
    r.setDouble("duration", 1000 + 500 * rnd.nextInt(7));
    r.setDouble("scale", Modes.THOMAS_SCALE);
    r.setDouble("speed", Modes.THOMAS_SPEED);
    boolean diag = rnd.nextDouble() < 0.4;
    r.setDouble("azimuthDeg", diag ? Modes.THOMAS_AZ : rnd.nextInt(360));
    r.setDouble("elevationDeg", diag ? Modes.THOMAS_EL : rnd.nextInt(121) - 60);
    r.setDouble("rollDeg", rnd.nextInt(360));
    r.setDouble("spinRpm", rnd.nextDouble() < 0.15 ? sign(rnd) * 0.02 : 0);
    p.machine().setJSONObject("thomas", r);
    p.machine().remove("canvasRotationRpm");
    p.machine().remove("table");
    return finish(p, "thomas");
  }

  /**
   * Drehtisch für Spirograph, Epizykel und Maurer-Rose: mit 40 % dreht der Tisch mit ±1/n RPM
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
