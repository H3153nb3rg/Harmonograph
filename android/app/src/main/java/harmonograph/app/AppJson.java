package harmonograph.app;

import harmonograph.core.Generator;
import harmonograph.core.Modes;
import harmonograph.core.Palette;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Parameter-JSON (Schema 1.0) auf Android: Gegenstück zu CoreJson und Params
 * im Desktop-Sketch, mit org.json aus dem System.
 */
final class AppJson {
  private AppJson() {}

  static JSONObject obj(JSONObject parent, String key) {
    JSONObject o = parent.optJSONObject(key);
    if (o == null) {
      o = new JSONObject();
      put(parent, key, o);
    }
    return o;
  }

  static void put(JSONObject o, String key, Object v) {
    try {
      o.put(key, v);
    } catch (JSONException e) {
      throw new IllegalArgumentException(e);
    }
  }

  static void def(JSONObject o, String key, Object v) {
    if (!o.has(key)) put(o, key, v);
  }

  static JSONObject copy(JSONObject o) {
    try {
      return new JSONObject(o.toString());
    } catch (JSONException e) {
      throw new IllegalArgumentException(e);
    }
  }

  /** Fehlende Felder ergänzen wie Params.normalize() am Desktop (nur was die App braucht). */
  static JSONObject normalize(JSONObject json) {
    def(json, "schemaVersion", "1.0");
    def(json, "type", "harmonograph-preset");
    def(json, "name", "ohne-name");
    normalizeMachine(obj(json, "machine"));
    JSONObject p = obj(json, "pen");
    p.remove("brightnessIndex");
    def(p, "style", "colored");
    def(p, "strokeWidthRel", 0.0008);
    def(p, "alpha", 0.5);
    def(p, "blendMode", "normal");
    if (!p.has("palette")) {
      JSONObject pal = new JSONObject();
      put(pal, "ref", "default-" + p.optString("style", "colored"));
      put(p, "palette", pal);
    }
    JSONObject rd = obj(json, "render");
    def(rd, "maxMinutes", 5000);
    JSONObject e = obj(json, "export");
    def(e, "background", "black");
    def(e, "marginRel", 0.05);
    return json;
  }

  /** Fehlende Maschinenwerte des aktiven Modus ergänzen, wie Params.normalizeMachine() am Desktop. */
  static void normalizeMachine(JSONObject m) {
    String mode = Modes.mode(reader(m));
    if (mode.equals(Generator.SPIROGRAPH)) {
      JSONObject s = obj(m, "spirograph");
      def(s, "ringTeeth", Modes.SPIRO_RING); def(s, "penDistance", Modes.SPIRO_PEN);
      JSONArray w = s.optJSONArray("wheels");
      if (w == null || w.length() == 0) {
        // älteres Format mit einem Rad direkt im Abschnitt: in die Räderliste übernehmen
        w = new JSONArray();
        JSONObject k = new JSONObject();
        put(k, "teeth", s.optDouble("wheelTeeth", Modes.SPIRO_WHEEL));
        put(k, "type", "epi".equals(s.optString("type", Modes.SPIRO_TYPE)) ? "epi" : "hypo");
        put(k, "speedRpm", s.optDouble("speedRpm", Modes.SPIRO_RPM));
        w.put(k);
        put(s, "wheels", w);
      }
      s.remove("type"); s.remove("wheelTeeth"); s.remove("speedRpm");
      for (int i = 0; i < w.length(); i++) {
        JSONObject k = w.optJSONObject(i);
        if (k == null) continue;
        def(k, "teeth", Modes.SPIRO_WHEEL); def(k, "type", Modes.SPIRO_TYPE); def(k, "speedRpm", Modes.SPIRO_RPM);
      }
    } else if (mode.equals(Generator.EPICYCLES)) {
      JSONObject e = obj(m, "epicycles");
      JSONArray c = e.optJSONArray("circles");
      if (c == null || c.length() == 0) {
        c = new JSONArray();
        for (double[] d : Modes.EPI_CIRCLES) {
          JSONObject k = new JSONObject();
          put(k, "radius", d[0]); put(k, "rpm", d[1]); put(k, "phaseDeg", d[2]);
          c.put(k);
        }
        put(e, "circles", c);
      }
      for (int i = 0; i < c.length(); i++) {
        JSONObject k = c.optJSONObject(i);
        if (k == null) continue;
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
      if (!r.has("showRose")) put(r, "showRose", false);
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

  /** Kurvenerzeuger für den Modus in machine.mode (gemeinsamer Kern: Modes). */
  static Generator generator(JSONObject machine) {
    return Modes.generator(reader(machine == null ? new JSONObject() : machine));
  }

  /** Pfadzugriff ("a.b.2.c") auf ein org.json-Objekt für den Rechenkern. */
  static Modes.Reader reader(final JSONObject root) {
    return new Modes.Reader() {
      @Override public double num(String path, double def) {
        Object v = resolve(root, path);
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) {
          try { return Double.parseDouble((String) v); } catch (NumberFormatException e) { return def; }
        }
        return def;
      }
      @Override public String str(String path, String def) {
        Object v = resolve(root, path);
        return v instanceof String ? (String) v : def;
      }
      @Override public int size(String path) {
        Object v = resolve(root, path);
        return v instanceof JSONArray ? ((JSONArray) v).length() : 0;
      }
      @Override public boolean bool(String path, boolean def) {
        Object v = resolve(root, path);
        if (v instanceof Boolean) return (Boolean) v;
        return v instanceof Number ? ((Number) v).doubleValue() != 0 : def;
      }
    };
  }

  static Object resolve(Object o, String path) {
    for (String k : path.split("\\.")) {
      if (o instanceof JSONObject) o = ((JSONObject) o).opt(k);
      else if (o instanceof JSONArray) {
        int i;
        try { i = Integer.parseInt(k); } catch (NumberFormatException e) { return null; }
        o = ((JSONArray) o).opt(i);
      } else return null;
    }
    return o;
  }

  static Palette palette(JSONObject o) {
    Palette p = new Palette();
    p.name = o.optString("name", "palette");
    p.interpolation = o.optString("interpolation", "rgb");
    p.mapping = o.optString("mapping", "pathLength");
    p.cycles = o.optDouble("cycles", 1);
    p.phase = o.optDouble("phase", 0);
    p.mirror = o.optBoolean("mirror", false);
    JSONArray st = o.optJSONArray("stops");
    int n = st == null ? 0 : st.length();
    float[] pos = new float[n], alpha = new float[n];
    int[] rgb = new int[n];
    for (int i = 0; i < n; i++) {
      JSONObject s = st.optJSONObject(i);
      if (s == null) s = new JSONObject();
      pos[i] = (float) s.optDouble("pos", n == 1 ? 0 : (double) i / (n - 1));
      rgb[i] = Palette.parseHex(s.optString("color", "#ffffff"));
      alpha[i] = (float) s.optDouble("alpha", 1);
    }
    p.setStops(pos, rgb, alpha);
    p.applyVariant(o.optString("variant", "original"));
    return p;
  }

  static JSONObject toJSON(Palette pal) {
    JSONObject o = new JSONObject();
    put(o, "name", pal.name);
    put(o, "interpolation", pal.interpolation);
    put(o, "mapping", pal.mapping);
    put(o, "cycles", pal.cycles);
    put(o, "mirror", pal.mirror);
    put(o, "phase", pal.phase);
    JSONArray st = new JSONArray();
    for (int i = 0; i < pal.pos.length; i++) {
      JSONObject s = new JSONObject();
      put(s, "pos", (double) pal.pos[i]);
      put(s, "color", pal.stopHex(i));
      put(s, "alpha", (double) pal.a[i]);
      st.put(s);
    }
    put(o, "stops", st);
    return o;
  }

  /**
   * Fingerabdruck des Bildinhalts, gleiches Verfahren wie Favorites.fingerprint()
   * am Desktop: SHA-1 über machine, pen (Palette aufgelöst, ohne ref und name)
   * und Hintergrund, Schlüssel sortiert, Zahlen mit 6 signifikanten Stellen.
   */
  static String fingerprint(JSONObject params, Palette resolved) {
    JSONObject c = copy(params);
    JSONObject pen = obj(c, "pen");
    JSONObject pal = toJSON(resolved);
    pal.remove("name");
    put(pen, "palette", pal);
    StringBuilder sb = new StringBuilder();
    sb.append("machine=");
    canonical(obj(c, "machine"), sb);
    sb.append(";pen=");
    canonical(pen, sb);
    String bg = obj(c, "export").optString("background", "black");
    sb.append(";background=").append("white".equals(bg) ? "white" : "black");
    try {
      byte[] h = MessageDigest.getInstance("SHA-1").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder();
      for (int i = 0; i < 4; i++) hex.append(String.format(Locale.ROOT, "%02x", h[i] & 255));
      return hex.toString();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  static void canonical(Object v, StringBuilder sb) {
    if (v instanceof JSONObject) {
      JSONObject o = (JSONObject) v;
      List<String> keys = new ArrayList<>();
      for (Iterator<String> it = o.keys(); it.hasNext(); ) keys.add(it.next());
      Collections.sort(keys);
      sb.append('{');
      for (String k : keys) {
        sb.append(k).append(':');
        canonical(o.opt(k), sb);
        sb.append(',');
      }
      sb.append('}');
    } else if (v instanceof JSONArray) {
      JSONArray a = (JSONArray) v;
      sb.append('[');
      for (int i = 0; i < a.length(); i++) {
        canonical(a.opt(i), sb);
        sb.append(',');
      }
      sb.append(']');
    } else if (v instanceof Number) {
      sb.append(String.format(Locale.ROOT, "%.6g", ((Number) v).doubleValue()));
    } else {
      sb.append(String.valueOf(v));
    }
  }
}
