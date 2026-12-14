import harmonograph.core.*;
import processing.data.JSONArray;
import processing.data.JSONObject;

/**
 * Parameter eines Bildes (Konzept Abschnitt 7, Schema 1.0).
 *
 * Das JSON-Objekt ist das eigentliche Modell: unbekannte Felder bleiben beim
 * Laden und Speichern erhalten. Fehlende Abschnitte werden mit Standardwerten ergänzt.
 */
public class Params {
  public static final String SCHEMA_VERSION = "1.0";
  public static final String SOFTWARE = "Harmonograph (Processing) 1.0";
  public static final String[] PEN_STYLES = { "colored", "rainbow", "analogue", "zebra", "yellow" };
  public static final String[] BLEND_MODES = { "normal", "add", "multiply" };

  public JSONObject json;

  public Params(JSONObject json) {
    this.json = json;
    normalize();
  }

  public static Params defaults() {
    return new Params(new JSONObject());
  }

  public Params copy() {
    return new Params(JSONObject.parse(json.toString()));
  }

  public String name() { return json.getString("name", "ohne-name"); }
  public void setName(String n) { json.setString("name", n); }

  public JSONObject machine() { return json.getJSONObject("machine"); }
  public JSONObject pen() { return json.getJSONObject("pen"); }
  public JSONObject render() { return json.getJSONObject("render"); }
  public JSONObject export() { return json.getJSONObject("export"); }
  public JSONObject video() { return json.getJSONObject("video"); }

  /** Ergänzt fehlende Felder und migriert ältere Schemas. */
  public void normalize() {
    String v = json.getString("schemaVersion", null);
    if (v == null) {
      // Vor 1.0 gab es kein Schema: Datei als 1.0 behandeln.
      json.setString("schemaVersion", SCHEMA_VERSION);
    }
    // Helligkeit gibt es nicht mehr (nur eine Kurve pro Bild): Deckkraft reicht.
    JSONObject oldPen = json.getJSONObject("pen");
    if (oldPen != null) oldPen.remove("brightnessIndex");
    // Hier künftige Migrationen einhängen: if (v.equals("1.0")) { ...; v = "1.1"; }
    if (!json.hasKey("type")) json.setString("type", "harmonograph-preset");
    if (!json.hasKey("name")) json.setString("name", "ohne-name");

    JSONObject m = obj(json, "machine");
    normalizeMachine(m);

    JSONObject p = obj(json, "pen");
    if (!p.hasKey("style")) p.setString("style", "colored");
    def(p, "strokeWidthRel", 0.0008);
    def(p, "alpha", 0.5);
    if (!p.hasKey("blendMode")) p.setString("blendMode", "normal");
    if (!p.hasKey("palette")) {
      JSONObject pal = new JSONObject();
      pal.setString("ref", "default-" + p.getString("style"));
      p.setJSONObject("palette", pal);
    }

    JSONObject rd = obj(json, "render");
    if (!rd.hasKey("live")) rd.setBoolean("live", false);
    def(rd, "acceleration", 500);
    if (!rd.hasKey("cutOutsidePixels")) rd.setBoolean("cutOutsidePixels", false);
    def(rd, "zoom", 1);
    def(rd, "maxMinutes", 5000);
    def(rd, "maxSegmentPx", 0.5);

    JSONObject e = obj(json, "export");
    def(e, "sizeCm", 42); def(e, "dpi", 360); def(e, "bitDepth", 16);
    if (!e.hasKey("colorSpace")) e.setString("colorSpace", "sRGB");
    if (!e.hasKey("background")) e.setString("background", "black");
    if (!e.hasKey("svgMono")) e.setBoolean("svgMono", false);
    def(e, "marginRel", 0.05);

    JSONObject vd = obj(json, "video");
    def(vd, "sizePx", 1080); def(vd, "fps", 30); def(vd, "durationSec", 30); def(vd, "holdSec", 3);
    if (!vd.hasKey("showMachine")) vd.setBoolean("showMachine", false);
  }

  /**
   * Fehlende Maschinenwerte des aktiven Modus ergänzen. Ein Harmonograph trägt
   * kein "mode"-Feld (so bleiben alte Presets und Favoriten-Fingerabdrücke
   * unverändert); andere Modi bekommen nur ihre eigenen Abschnitte.
   */
  public static void normalizeMachine(JSONObject m) {
    String mode = CoreJson.mode(m);
    if (mode.equals(Generator.SPIROGRAPH)) {
      JSONObject s = obj(m, "spirograph");
      def(s, "ringTeeth", Modes.SPIRO_RING); def(s, "penDistance", Modes.SPIRO_PEN);
      JSONArray w = s.getJSONArray("wheels");
      if (w == null || w.size() == 0) {
        // älteres Format mit einem Rad direkt im Abschnitt: in die Räderliste übernehmen
        w = new JSONArray();
        w.append(wheel(s.getDouble("wheelTeeth", Modes.SPIRO_WHEEL), "epi".equals(s.getString("type", Modes.SPIRO_TYPE)),
          s.getDouble("speedRpm", Modes.SPIRO_RPM)));
        s.setJSONArray("wheels", w);
      }
      s.remove("type"); s.remove("wheelTeeth"); s.remove("speedRpm");
      for (int i = 0; i < w.size(); i++) {
        JSONObject k = w.getJSONObject(i);
        def(k, "teeth", Modes.SPIRO_WHEEL);
        if (!k.hasKey("type")) k.setString("type", Modes.SPIRO_TYPE);
        def(k, "speedRpm", Modes.SPIRO_RPM);
      }
    } else if (mode.equals(Generator.EPICYCLES)) {
      JSONObject e = obj(m, "epicycles");
      JSONArray c = e.getJSONArray("circles");
      if (c == null || c.size() == 0) {
        c = new JSONArray();
        for (double[] d : Modes.EPI_CIRCLES) c.append(circle(d[0], d[1], d[2]));
        e.setJSONArray("circles", c);
      }
      for (int i = 0; i < c.size(); i++) {
        JSONObject k = c.getJSONObject(i);
        def(k, "radius", 0); def(k, "rpm", 0); def(k, "phaseDeg", 0);
      }
    } else if (mode.equals(Generator.THOMAS)) {
      JSONObject r = obj(m, "thomas");
      def(r, "b", Modes.THOMAS_B);
      JSONObject st = obj(r, "start");
      def(st, "x", Modes.THOMAS_X0); def(st, "y", Modes.THOMAS_Y0); def(st, "z", Modes.THOMAS_Z0);
      def(r, "skip", Modes.THOMAS_SKIP); def(r, "duration", Modes.THOMAS_DURATION); def(r, "scale", Modes.THOMAS_SCALE); def(r, "speed", Modes.THOMAS_SPEED);
      def(r, "azimuthDeg", Modes.THOMAS_AZ); def(r, "elevationDeg", Modes.THOMAS_EL);
      def(r, "rollDeg", 0); def(r, "spinRpm", 0);
    } else if (mode.equals(Generator.MAURER)) {
      JSONObject r = obj(m, "maurer");
      def(r, "n", Modes.MAURER_N); def(r, "d", Modes.MAURER_D); def(r, "radius", Modes.MAURER_RADIUS);
      def(r, "speedRpm", Modes.MAURER_RPM);
      if (!r.hasKey("showRose")) r.setBoolean("showRose", false);
    } else {
      def(m, "canvasRotationRpm", 0.5);
      JSONObject b = obj(m, "base");
      def(b, "offsetX", 0); def(b, "offsetY", -500); def(b, "handDistance", 600);
      JSONObject l = obj(m, "leftHand");
      def(l, "speedRpm", 3); def(l, "arm1Length", 100); def(l, "arm2Length", 600); def(l, "offsetAngleDeg", 0);
      JSONObject r = obj(m, "rightHand");
      def(r, "speedRpm", -2); def(r, "arm1Length", 100); def(r, "arm2Length", 650); def(r, "arm2Extension", 50);
    }
  }

  public static JSONObject wheel(double teeth, boolean epi, double speedRpm) {
    JSONObject k = new JSONObject();
    def(k, "teeth", teeth);
    k.setString("type", epi ? "epi" : "hypo");
    def(k, "speedRpm", speedRpm);
    return k;
  }

  public static JSONObject circle(double radius, double rpm, double phaseDeg) {
    JSONObject k = new JSONObject();
    def(k, "radius", radius); def(k, "rpm", rpm); def(k, "phaseDeg", phaseDeg);
    return k;
  }

  public String mode() { return CoreJson.mode(machine()); }

  static JSONObject obj(JSONObject parent, String key) {
    JSONObject o = parent.getJSONObject(key);
    if (o == null) { o = new JSONObject(); parent.setJSONObject(key, o); }
    return o;
  }

  static void def(JSONObject o, String key, double v) {
    if (!o.hasKey(key)) {
      if (v == Math.rint(v) && Math.abs(v) < 1e9) o.setInt(key, (int) v); else o.setDouble(key, v);
    }
  }

  // ---- Bequeme Zugriffe ----
  public boolean blackBackground() { return !"white".equals(export().getString("background", "black")); }
  /** SVG einfarbig: schwarzer Strich auf weißem Grund, unabhängig von Palette und Hintergrund. */
  public boolean svgMono() { return export().getBoolean("svgMono", false); }
  public double marginRel() { return export().getDouble("marginRel", 0.05); }
  public double zoom() { return render().getDouble("zoom", 1); }
  public boolean cut() { return render().getBoolean("cutOutsidePixels", false); }
  public double strokeWidthRel() { return pen().getDouble("strokeWidthRel", 0.0008); }
  public String blendMode() { return pen().getString("blendMode", "normal"); }

  public float alphaFactor() {
    return (float) Math.max(0, Math.min(1, pen().getDouble("alpha", 0.5)));
  }

  public int exportSizePx() {
    double cm = export().getDouble("sizeCm", 42);
    double dpi = export().getDouble("dpi", 360);
    return (int) Math.round(cm / 2.54 * dpi);
  }

  public String toJSONString() { return json.toString(); }

  /** Zahlenwert in einem Pfad wie "machine.leftHand.speedRpm" oder "machine.epicycles.circles.0.rpm" lesen. */
  public double get(String path) {
    return CoreJson.reader(json).num(path, 0);
  }

  /** Zahlenwert in einem Pfad setzen (Zahlen im Pfad sind Array-Indizes). */
  public void set(String path, double v) {
    String[] k = path.split("\\.");
    Object o = json;
    for (int i = 0; i < k.length - 1; i++) {
      if (o instanceof JSONArray) o = ((JSONArray) o).getJSONObject(Integer.parseInt(k[i]));
      else {
        JSONObject j = (JSONObject) o;
        Object next = j.hasKey(k[i]) ? j.get(k[i]) : null;
        o = next instanceof JSONArray ? next : obj(j, k[i]);
      }
    }
    String last = k[k.length - 1];
    if (o instanceof JSONArray) ((JSONArray) o).setDouble(Integer.parseInt(last), v);
    else ((JSONObject) o).setDouble(last, v);
  }

  static JSONArray arr(double... v) {
    JSONArray a = new JSONArray();
    for (double d : v) a.append(d);
    return a;
  }
}
