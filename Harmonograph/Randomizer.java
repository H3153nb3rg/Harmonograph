import java.util.Random;
import processing.data.JSONObject;

/**
 * Zufallsgenerator für die Maschine, portiert aus htmlspirograph.com
 * (randomizer(3), Knopf "D"). Werte und Wahrscheinlichkeiten wie im Original;
 * Stift, Palette, Export und Video bleiben unverändert.
 */
public class Randomizer {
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
