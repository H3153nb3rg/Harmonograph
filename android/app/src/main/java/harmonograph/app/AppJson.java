package harmonograph.app;

import harmonograph.core.Machine;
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
    JSONObject m = obj(json, "machine");
    def(m, "canvasRotationRpm", 0.5);
    JSONObject b = obj(m, "base");
    def(b, "offsetX", 0); def(b, "offsetY", -500); def(b, "handDistance", 600);
    JSONObject l = obj(m, "leftHand");
    def(l, "speedRpm", 3); def(l, "arm1Length", 100); def(l, "arm2Length", 600); def(l, "offsetAngleDeg", 0);
    JSONObject r = obj(m, "rightHand");
    def(r, "speedRpm", -2); def(r, "arm1Length", 100); def(r, "arm2Length", 650); def(r, "arm2Extension", 50);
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

  static Machine machine(JSONObject machine) {
    Machine m = new Machine();
    m.canvasRpm = machine.optDouble("canvasRotationRpm", 0);
    JSONObject b = machine.optJSONObject("base");
    if (b == null) b = new JSONObject();
    m.offsetX = b.optDouble("offsetX", 0);
    m.offsetY = b.optDouble("offsetY", -500);
    m.handDistance = b.optDouble("handDistance", 600);
    JSONObject l = machine.optJSONObject("leftHand");
    if (l == null) l = new JSONObject();
    m.leftRpm = l.optDouble("speedRpm", 1);
    m.leftArm1 = l.optDouble("arm1Length", 100);
    m.leftArm2 = l.optDouble("arm2Length", 600);
    m.leftOffsetRad = Math.toRadians(l.optDouble("offsetAngleDeg", 0));
    JSONObject r = machine.optJSONObject("rightHand");
    if (r == null) r = new JSONObject();
    m.rightRpm = r.optDouble("speedRpm", 1);
    m.rightArm1 = r.optDouble("arm1Length", 100);
    m.rightArm2 = r.optDouble("arm2Length", 600);
    m.rightExt = r.optDouble("arm2Extension", 0);
    return m;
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
