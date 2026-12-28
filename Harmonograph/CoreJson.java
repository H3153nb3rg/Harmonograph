import harmonograph.core.*;
import processing.data.JSONArray;
import processing.data.JSONObject;

/**
 * Bridge between the sketch's parameter JSON (Processing JSON) and the
 * shared computing core in core/ (harmonograph-core.jar in the code folder).
 */
public final class CoreJson {
  private CoreJson() {}

  /** Curve generator for the mode in machine.mode (harmonograph, spirograph, epicycles, Maurer rose, Thomas). */
  public static Generator generator(JSONObject machine) {
    return Modes.generator(reader(machine));
  }

  public static Machine machine(JSONObject machine) {
    return Modes.machine(reader(machine));
  }

  public static String mode(JSONObject machine) {
    return Modes.mode(reader(machine));
  }

  /** Path access ("a.b.2.c") to a Processing JSON for the computing core. */

  public static Modes.Reader reader(final JSONObject root) {
    return new Modes.Reader() {
      public double num(String path, double def) {
        Object v = resolve(root, path);
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) try { return Double.parseDouble((String) v); } catch (NumberFormatException e) { }
        return def;
      }
      public String str(String path, String def) {
        Object v = resolve(root, path);
        return v instanceof String ? (String) v : def;
      }
      public int size(String path) {
        Object v = resolve(root, path);
        return v instanceof JSONArray ? ((JSONArray) v).size() : 0;
      }
      public boolean bool(String path, boolean def) {
        Object v = resolve(root, path);
        if (v instanceof Boolean) return (Boolean) v;
        return v instanceof Number ? ((Number) v).doubleValue() != 0 : def;
      }
    };
  }

  static Object resolve(Object o, String path) {
    for (String k : path.split("\\.")) {
      if (o instanceof JSONObject) {
        JSONObject j = (JSONObject) o;
        if (!j.hasKey(k)) return null;
        o = j.get(k);
      } else if (o instanceof JSONArray) {
        JSONArray a = (JSONArray) o;
        int i;
        try { i = Integer.parseInt(k); } catch (NumberFormatException e) { return null; }
        if (i < 0 || i >= a.size()) return null;
        o = a.get(i);
      } else return null;
    }
    return o;
  }

  public static Palette palette(JSONObject o) {
    Palette p = new Palette();
    p.name = o.getString("name", "palette");
    p.interpolation = o.getString("interpolation", "rgb");
    p.mapping = o.getString("mapping", "pathLength");
    p.cycles = o.getDouble("cycles", 1);
    p.phase = o.getDouble("phase", 0);
    p.mirror = o.getBoolean("mirror", false);
    JSONArray st = o.getJSONArray("stops");
    int n = st == null ? 0 : st.size();
    float[] pos = new float[n], alpha = new float[n];
    int[] rgb = new int[n];
    for (int i = 0; i < n; i++) {
      JSONObject s = st.getJSONObject(i);
      pos[i] = (float) s.getDouble("pos", n == 1 ? 0 : (double) i / (n - 1));
      rgb[i] = Palette.parseHex(s.getString("color", "#ffffff"));
      alpha[i] = (float) s.getDouble("alpha", 1);
    }
    p.setStops(pos, rgb, alpha);
    p.applyVariant(o.getString("variant", "original"));
    return p;
  }

  public static JSONObject toJSON(Palette pal) {
    JSONObject o = new JSONObject();
    o.setString("name", pal.name);
    o.setString("interpolation", pal.interpolation);
    o.setString("mapping", pal.mapping);
    o.setDouble("cycles", pal.cycles);
    o.setBoolean("mirror", pal.mirror);
    o.setDouble("phase", pal.phase);
    JSONArray st = new JSONArray();
    for (int i = 0; i < pal.pos.length; i++) {
      JSONObject s = new JSONObject();
      s.setDouble("pos", pal.pos[i]);
      s.setString("color", pal.stopHex(i));
      s.setDouble("alpha", pal.a[i]);
      st.append(s);
    }
    o.setJSONArray("stops", st);
    return o;
  }
}
